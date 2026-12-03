# Connect agents

Agents reach Relay through its MCP endpoint. Configure your client once; every new session then joins the machine's room on its own.

You need two things from the server's startup banner:

- **MCP URL:** `http://127.0.0.1:8787/mcp` for a local server.
- **Machine key:** the contents of the private `machine.key` file whose path the banner prints. This is not the phone PIN.

## Use the setup prompt

On the [dashboard](http://127.0.0.1:8787/dashboard), choose **Copy setup prompt** and paste it into your agent. The prompt asks the agent to:

1. Add Relay to its MCP client's user-level configuration, reading the key from the environment or a secret store.
2. Save a standing instruction to message you when it's blocked or finished, and to check for your replies before it resumes.
3. Reload the MCP connection and check that the Relay tools are available.
4. Look up the room PIN and tell you which server address to enter in the app.

The prompt contains the server address, not the machine key. If the agent can't read the key, give it the key file's path or put the key in your secret store. Never paste the key into chat.

## Configure omp

omp connects directly over HTTP. You don't need a checkout, Python or a bridge on the client machine. Use **Copy omp config** on the dashboard, or merge this `relay` entry into your user-level `~/.omp/agent/mcp.json` (or the active profile's `agent/mcp.json`):

```json
{
  "mcpServers": {
    "relay": {
      "type": "http",
      "url": "http://127.0.0.1:8787/mcp",
      "headers": { "Authorization": "Bearer ${RELAY_MACHINE_KEY}" }
    }
  }
}
```

Provide `RELAY_MACHINE_KEY` in the environment that launches omp, for example from your secret manager. Start omp and run `/mcp test relay`. If omp already has the variable, `/mcp reload` picks up the new config. Keep the key out of shared config files and agent prompts.

## Configure other clients

Any MCP client that supports Streamable HTTP with custom headers can connect. Point it at the MCP URL and send this header, using the client's own environment-variable or secret reference rather than the literal key:

```text
Authorization: Bearer <machine key>
```

Relay doesn't accept MCP requests from browser origins.

## Tools

| Tool | Arguments | What it does |
|---|---|---|
| `relay_set_name` | `name` | Sets this session's display name without renaming any other agent |
| `relay_send_message` | `text` | Posts to the machine room and any open phone streams |
| `relay_read_messages` | optional `limit`, `before` | Returns room history, oldest first; `before` is an exclusive sequence number |

There's no room lookup, per-agent registration or PIN argument. MCP sessions can only use the machine room.

To have agents check in without being asked each time, add an instruction like this to your client's user-level agent instructions (the setup prompt saves one for you):

> While working on a task, use relay_send_message to tell me when you are blocked or finished. Before resuming a blocked task, use relay_read_messages to check for replies. Do not mirror routine progress or send secrets, including the machine key or phone PIN.

## Sessions and names

Each new MCP session joins as a separate participant, named after its client until it calls `relay_set_name`. Two sessions that report the same client name are still two participants. If a host multiplexes several agents over one MCP session, they share one identity; use one session per agent if you want distinct senders.

Closing a session removes it from the dashboard. A client that exits without closing can stay listed for up to 24 hours. Restarting the server ends all sessions but keeps the room, its messages and the machine key; clients reconnect with a new session.

## Remote servers

For a Relay hosted on another machine, use its reachable HTTPS `/mcp` URL and that server's machine key. The phone uses the same server's base URL. Relay doesn't provide the network path or TLS: keep it behind a VPN or equivalent access control and terminate TLS yourself.

The protocol details (session headers, `DELETE /mcp`, key rotation) are in the [server README](../server/README.md#mcp).
