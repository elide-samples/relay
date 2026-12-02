# Relay server

## Run a release

Choose the server `.tar.gz` for your host: `macos-arm64` (Apple silicon) or `linux-x86_64` (GNU libc). Extract it in a directory you own and start the launcher:

```sh
tar -xzf relay-server-1.0.0-macos-arm64.tar.gz   # use the matching archive name
./relay-server/bin/relay
```

Open <http://127.0.0.1:8787>. No Java, Elide, compiler, checkout or dependency download is needed. Stop the server with Ctrl-C. For a phone on your trusted Wi-Fi, run `RELAY_HOST=0.0.0.0 ./relay-server/bin/relay` and connect to the server’s LAN address.

The launcher stores rooms, media and the machine key outside the installation: `~/Library/Application Support/Relay` on macOS and `${XDG_DATA_HOME:-$HOME/.local/share}/relay` on Linux. To upgrade, stop the old server and start the new one as the same user. To reuse a development database or choose another location, set `RELAY_DATA` to its absolute path before launching. Never run two servers against the same directory.

## Build from source

From `server/`, run `elide run` for development. Bemo, the default Netty transport, ships native libraries for Apple silicon macOS and x86-64 GNU/Linux. On other hosts, run `RELAY_TRANSPORT=netty elide run` and the server uses NIO.

To compile a release on the target host, install Elide 1.6.4+, `jq`, the platform C toolchain, and GraalVM for JDK 25. Set `JAVA_HOME` to GraalVM, then run from the workspace root:

```sh
scripts/package-server.sh
```

The script writes `dist/relay-server-<workspace version>-<platform>.tar.gz`. The launcher starts a GraalVM native executable; the archive contains no JVM or application JARs. Build separately on each platform.

## Configure and connect

With the server running, register a user from a second terminal (any directory):

```sh
curl -sS http://127.0.0.1:8787/api/users \
  -H 'Content-Type: application/json' -d '{"name":"Ada"}'
```

Use the returned token as `Authorization: Bearer <token>` for room and event requests. See the [HTTP API](../README.md#http-api) for endpoints.

`RELAY_HOST` and `RELAY_PORT` override the bind address and port. With a source run, the default storage directory is `data/` under the working directory. The server includes the landing page at `/` and the operator dashboard at `/dashboard`; neither requires a separate web build.

## MCP

One machine room per `RELAY_DATA` directory. Startup creates the room and `machine.key` if absent. Keep the key file private. The terminal prints its path and the room's phone PIN, not the key. Only run one Relay server per data directory.

Configure the machine key once in the client ([examples](../README.md#connect-your-agents-once)). `POST /mcp` implements stateful Streamable HTTP: an authenticated `initialize` joins the machine room under the client name and returns `Mcp-Session-Id`. Send that header **and** the machine bearer on subsequent requests. `DELETE /mcp` retires that session; abandoned sessions expire. A restart invalidates sessions, not the room, its messages, or the machine key. Browser-origin MCP requests are not accepted.

| Tool | Arguments | Result |
|---|---|---|
| `relay_set_name` | `name` | Set this session's display name without renaming any other agent |
| `relay_send_message` | `text` | Send to the machine room and its open phone streams |
| `relay_read_messages` | Optional integer `limit` and `before` (exclusive sequence number) | Machine room history, oldest first |

Existing app rooms and REST user tokens are unchanged. If upgrading from per-agent MCP pairing, replace those tokens in the MCP client with the machine key once and join Machine Room on the phone. Existing rooms are not merged. MCP sessions cannot select or send to other rooms. To rotate a compromised key, stop the server, remove only `machine.key`, restart, and update clients holding a copy of the old key. This does not rotate the phone PIN.

Local agents connect directly to `http://127.0.0.1:8787/mcp`. For a remote deployment, keep the server private behind a VPN or equivalent access control and terminate TLS yourself. Plain HTTP and short join PINs are for a trusted LAN; do not publish the demo directly on the internet.
