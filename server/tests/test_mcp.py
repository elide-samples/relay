"""End-to-end machine room checks: python3 server/tests/test_mcp.py."""

from concurrent.futures import ThreadPoolExecutor
import fcntl
import json
import os
from pathlib import Path
import signal
import socket
import subprocess
import tempfile
import time
import unittest
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[2]
VERSION = "2025-11-25"


def rpc(method, params=None, request_id=1):
    return {"jsonrpc": "2.0", "id": request_id, "method": method, "params": params or {}}


def initialize(name):
    return rpc("initialize", {"protocolVersion": VERSION, "capabilities": {}, "clientInfo": {"name": name, "version": "1"}})


def tool(name, args, request_id=1):
    return rpc("tools/call", {"name": name, "arguments": args}, request_id)


def result(payload):
    value = payload["result"]
    assert not value.get("isError"), value["content"]
    return json.loads(value["content"][0]["text"])


class RelayMcpTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        data = tempfile.TemporaryDirectory()
        cls.addClassCleanup(data.cleanup)
        cls.data = Path(data.name)
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            cls.port = sock.getsockname()[1]
        cls.url = f"http://127.0.0.1:{cls.port}"
        cls.addClassCleanup(cls.stop)
        cls.start()
        cls.key = (cls.data / "machine.key").read_text().strip()

    @classmethod
    def start(cls):
        command = [os.environ["RELAY_TEST_BINARY"]] if "RELAY_TEST_BINARY" in os.environ else ["elide", "--no-env", "run", "server"]
        cls.server = subprocess.Popen(command, cwd=ROOT, start_new_session=True,
                                      env=dict(os.environ, RELAY_HOST="127.0.0.1", RELAY_PORT=str(cls.port),
                                               RELAY_DATA=str(cls.data), RELAY_TRANSPORT="netty"))
        deadline = time.monotonic() + 120
        while time.monotonic() < deadline and cls.server.poll() is None:
            try:
                with urlopen(cls.url + "/api/health", timeout=1):
                    return
            except URLError:
                time.sleep(.1)
        raise RuntimeError("Isolated Relay server did not start")

    @classmethod
    def stop(cls):
        if cls.server.poll() is None:
            os.killpg(cls.server.pid, signal.SIGTERM)
            cls.server.wait(timeout=15)
            # The launcher can exit before its JVM finishes draining event streams.
            lock = cls.data / "server.lock"
            if lock.exists():
                with lock.open("r+") as file:
                    deadline = time.monotonic() + 15
                    while True:
                        try:
                            fcntl.lockf(file, fcntl.LOCK_EX | fcntl.LOCK_NB)
                            break
                        except BlockingIOError:
                            if time.monotonic() >= deadline:
                                raise RuntimeError("Relay JVM did not release the data directory")
                            time.sleep(.05)

    def request(self, path, body=None, token=None, session=None, method=None, **headers):
        if token:
            headers["Authorization"] = "Bearer " + token
        if session:
            headers["Mcp-Session-Id"] = session
            headers["MCP-Protocol-Version"] = VERSION
        headers.update({"Content-Type": "application/json", "Accept": "application/json, text/event-stream"})
        data = None if body is None else json.dumps(body).encode()
        return urlopen(Request(self.url + path, data=data, method=method, headers=headers), timeout=5)

    def api(self, *args, **kwargs):
        with self.request(*args, **kwargs) as response:
            return json.load(response)

    def denied(self, status, *args, **kwargs):
        with self.assertRaises(HTTPError) as err:
            self.request(*args, **kwargs)
        self.assertEqual(err.exception.code, status)
        err.exception.close()

    def join(self, name):
        with self.request("/mcp", initialize(name), self.key) as response:
            self.assertEqual(VERSION, json.load(response)["result"]["protocolVersion"])
            return response.headers["Mcp-Session-Id"]

    def call(self, session, tool_name, **args):
        return result(self.api("/mcp", tool(tool_name, args), self.key, session))

    def test_agents_auto_join_name_and_chat(self):
        pin = self.api("/api/machine-room", token=self.key)["pin"]
        phone = self.api("/api/users", {"name": "Operator"})["token"]
        path = f"/api/rooms/{pin}"
        self.api(path + "/join", {}, phone)
        with ThreadPoolExecutor(2) as pool:
            a, b = pool.map(self.join, ["Same MCP client"] * 2)
        self.assertTrue(a and b and a != b)
        self.assertEqual(self.api("/api/agents"), {"agents": [{"name": "Same MCP client"}] * 2})
        self.call(a, "relay_set_name", name=" Builder ")
        self.call(b, "relay_set_name", name="Reviewer")
        rejected = self.api("/mcp", tool("relay_set_name", {"name": "  "}), self.key, a)
        self.assertTrue(rejected["result"]["isError"])
        with self.request("/api/events", token=phone) as stream:
            self.assertTrue(stream.readline().startswith(b":"))
            self.assertCountEqual(self.api("/api/agents")["agents"], [{"name": "Builder"}, {"name": "Reviewer"}])
            m = self.call(a, "relay_send_message", text="Ready?")["message"]
            self.assertEqual(stream.readline(), b"\n")
            self.assertEqual(json.loads(stream.readline().removeprefix(b"data: "))["message"], m)
        n = self.call(b, "relay_send_message", text="Reviewing")["message"]
        self.assertEqual((m["userName"], n["userName"]), ("Builder", "Reviewer"))
        self.assertNotEqual(m["userId"], n["userId"])
        self.api(path + "/messages", {"text": "Approved"}, phone)
        self.assertEqual(self.call(a, "relay_read_messages", limit=1)["messages"][0]["text"], "Approved")
        other = self.api("/api/rooms", {"name": "Private"}, phone)["room"]["pin"]
        self.assertTrue(self.api("/mcp", tool("relay_send_message", {"pin": other, "text": "wrong room"}), self.key, a)["result"]["isError"])
        for s in (a, b):
            with self.request("/mcp", token=self.key, session=s, method="DELETE"):
                pass
            self.denied(404, "/mcp", rpc("ping"), self.key, s)
            self.assertEqual(self.api("/api/agents"), {"agents": [{"name": "Reviewer"}] if s == a else []})
        self.assertEqual(self.api(path + "/join", {}, phone)["room"]["members"], 1)
        self.assertEqual(self.api(f"/api/rooms/{other}/messages", token=phone)["messages"], [])

    def test_access_and_protocol(self):
        human = self.api("/api/users", {"name": "Local user"})["token"]
        for key in [None, "bad", human]:
            self.denied(401, "/mcp", initialize("Agent"), key)
            self.denied(401, "/api/machine-room", token=key)
        self.denied(401, "/api/rooms", token=self.key)
        self.denied(403, "/mcp", initialize("Agent"), self.key, Origin="https://other.example")
        self.denied(400, "/mcp", rpc("ping"), self.key)
        self.denied(404, "/mcp", rpc("ping"), self.key, "no-such-session")
        s = self.join("Agent")
        self.denied(401, "/mcp", rpc("ping"), human, s)
        tools = self.api("/mcp", rpc("tools/list"), self.key, s)["result"]["tools"]
        self.assertEqual({t['name'] for t in tools}, {"relay_read_messages", "relay_send_message", "relay_set_name"})
        with self.request("/mcp", {"jsonrpc": "2.0", "method": "notifications/initialized"}, self.key, s) as response:
            self.assertEqual((202, b""), (response.status, response.read()))
        self.denied(400, "/mcp", initialize("Agent"), self.key, **{"MCP-Protocol-Version": "unknown"})
        headers = {"Authorization": "Bearer " + self.key, "Content-Type": "application/json", "Mcp-Session-Id": s}
        chunk = b" " * 8192
        for data in [chunk * 5, iter([chunk] * 5)]:
            with self.assertRaises(HTTPError) as err:
                urlopen(Request(self.url + "/mcp", data=data, headers=headers), timeout=5)
            self.assertEqual(413, err.exception.code)
            err.exception.close()
        self.request("/mcp", token=self.key, session=s, method="DELETE").close()

    def test_new_session_after_restart_keeps_room_history(self):
        room = self.api("/api/machine-room", token=self.key)
        s = self.join("Before restart")
        before = self.call(s, "relay_send_message", text="Durable")["message"]
        self.stop()
        self.start()
        self.assertEqual(room, self.api("/api/machine-room", token=self.key))
        self.denied(404, "/mcp", rpc("ping"), self.key, s)
        self.assertEqual(self.api("/api/agents"), {"agents": []})
        fresh = self.join("After restart")
        self.addCleanup(lambda: self.request("/mcp", token=self.key, session=fresh, method="DELETE").close())
        self.assertEqual(self.call(fresh, "relay_read_messages", limit=1)["messages"], [before])
        self.assertEqual(self.call(fresh, "relay_send_message", text="Still here")["message"]["userName"], "After restart")


if __name__ == "__main__":
    unittest.main()
