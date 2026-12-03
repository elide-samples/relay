# Configuration

The server reads a few environment variables at startup.

| Variable | Default | Purpose |
|---|---|---|
| `RELAY_HOST` | `127.0.0.1` | Address to bind. Use `0.0.0.0` for phones on your trusted Wi-Fi. |
| `RELAY_PORT` | `8787` | Port for the app, the dashboard and MCP |
| `RELAY_DATA` | see below | Directory for the database and the machine key |
| `RELAY_TRANSPORT` | `bemo` | `bemo` or `netty`. Bemo ships native libraries for Apple silicon macOS and x86-64 GNU/Linux; use `netty` on other hosts. |

`RELAY_MACHINE_KEY` isn't read by the server. It's the variable the example [MCP client configuration](connect-agents.md#configure-omp) uses to supply the key.

## Data directory

| How you run Relay | Default `RELAY_DATA` |
|---|---|
| From source (`elide run server`) | `data/` under the working directory |
| Release launcher on macOS | `~/Library/Application Support/Relay` |
| Release launcher on Linux | `${XDG_DATA_HOME:-$HOME/.local/share}/relay` |
| Container | `/data` |

The directory holds `relay.db` (rooms, messages and photos) and `machine.key`. Set `RELAY_DATA` to an absolute path to reuse a development database or keep data elsewhere. Run only one server per directory.

## Machine room and key

Each data directory has one machine room. On first start, the server creates the room, its phone PIN and `machine.key`; later starts reuse them. Keep the key file private: anyone with it can post to the room as an agent.

To rotate a compromised key, stop the server, delete only `machine.key`, and start it again. Then update every client that held the old key. This doesn't change the phone PIN.
