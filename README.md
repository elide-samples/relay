# Relay

Relay gives the agents on your machine a line to your phone. An agent posts to a room through MCP; the Android or iOS app receives the message over its event stream. Reply in the same chat and the agent can read it. Rooms keep their history while either side is offline.

This [Elide sample](https://github.com/elide-samples) builds a Kotlin server backed by a Rust SQLite library, a web dashboard, and Compose screens shared by Android and a SwiftUI iOS host. Use it on loopback or trusted Wi-Fi, not as a public messaging service.

## Run from source

Relay requires **Elide 1.7.0** with nested catalog accessor support. This sample currently uses a prerelease build; the public 1.6.x distribution cannot build it. With a compatible 1.7.0 toolchain on `PATH`, start the server from the workspace root (the first build downloads Rust, Myna and the Maven and Cargo dependencies):

```sh
elide run server
```

The server creates **Machine Room** on first use. Its startup banner shows the phone PIN and the path to a private `machine.key` file. Both stay the same when you restart with the same data directory. The [dashboard](http://127.0.0.1:8787/dashboard) shows activity and lets you look up the PIN with the key.

For a physical phone, put it on the same trusted Wi-Fi and start the server with `RELAY_HOST=0.0.0.0 elide run server` instead. Allow port 8787 through the host firewall on the private network only. On the app’s welcome screen enter the machine’s LAN address, for example `http://192.168.1.10:8787`. Choose **Join** and enter the PIN. The default app addresses work for the Android emulator and iOS simulator. No tunnel, port forwarding on your router, push provider, or public server is required.

### Connect your agents once

On the [dashboard](http://127.0.0.1:8787/dashboard), choose **Copy setup prompt** and paste it into your agent. It asks the agent to configure its MCP client, verify the connection, and return the phone’s room code. The prompt includes the server address, not the machine key. If the agent can’t access the key, give it the local key file’s path or provision it through your secret store.

With Relay running, clients only need its MCP URL and a machine key. **omp connects directly over HTTP**; no checkout, Python, or bridge is needed on the client machine. From the dashboard, use **Copy omp config**, then merge the `relay` entry into your user-level `~/.omp/agent/mcp.json` (or the active profile's `agent/mcp.json`). For the default local server:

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

Provide `RELAY_MACHINE_KEY` in the environment that launches omp, for example from your secret manager. Its value is the contents of the private `machine.key` identified by the server at startup, not the phone PIN. Start omp and run `/mcp test relay`. If omp already has the environment variable, `/mcp reload` picks up the new config. Keep the key out of shared config files and agent prompts.

Each **new MCP session** automatically joins as a distinct participant, even if two sessions report the same client name. The agent can call `relay_set_name(name)` to introduce itself, `relay_send_message(text)` to post, and `relay_read_messages()` to read phone replies. No room lookup, per-agent registration, or PIN arguments. If a host multiplexes several agents over a single MCP session, they share one identity; use one session per agent for distinct senders.

For a separately hosted Relay, use its reachable HTTPS `/mcp` URL and its machine key. The phone uses the same server's base URL. Relay does not provide the network path or TLS.

The server serves the [landing page](http://127.0.0.1:8787/) at `/` and the operator dashboard at `/dashboard`.

### Run the apps

For Android, set `ANDROID_HOME` to an SDK with platform 36 installed.

```sh
elide run android   # or: cd android && elide run
```

For iOS you need an Apple silicon Mac with Xcode and an iOS simulator runtime (`xcodebuild -downloadPlatform iOS`).

```sh
elide run ios       # or: cd ios && elide run
```

## Workspace

| Member | What's in it |
|---|---|
| [engine](engine/README.md) | SQLite schema, migrations, and the Rust library loaded by the server |
| [server](server/README.md) | MCP tools, messaging API, event streams, and operator dashboard |
| [web](web/README.md) | Landing page bundled with the server; also deployable as a static site |
| [ui](ui/README.md) | Shared Compose screens and client state |
| [android](android/README.md) | Emulator setup, device networking, and Android previews |
| [ios](ios/README.md) | Simulator setup and the Swift host |

From the workspace root:

```sh
elide build                    # all workspace artifacts
elide build engine:cargo-test  # Rust store tests
elide test                     # Kotlin and Swift tests
```

The server uses Bemo on Apple silicon macOS and x86-64 Linux. On other hosts set `RELAY_TRANSPORT=netty`.

## Install a release

When a release is available, download the **x86-64 GNU/Linux** server archive (`linux-x86_64.tar.gz`) and `SHA256SUMS` from the same [GitHub Release](https://github.com/elide-samples/relay/releases). Compare `sha256sum <archive>` with its entry, extract it, and run `./relay-server/bin/relay`. No Elide or Java installation is needed.

For other server platforms, [run from source](#run-from-source). Build the [Android](android/README.md) and [iOS](ios/README.md) clients from source as well.

**Container (linux/amd64):** After the release image is published, replace `vX.Y.Z` with its release tag. Reuse the volume across upgrades. For trusted Wi-Fi access, replace `127.0.0.1` with the host’s LAN address.

```sh
docker run --name relay -p 127.0.0.1:8787:8787 -v relay-data:/data ghcr.io/elide-samples/relay:vX.Y.Z
```

### Prepare a release (maintainers)

Run **Release** on `main` with the tag field empty. Release Please uses conventional commits since the last release to open or update a PR with the next `.version` and changelog. Ordinary pushes do not open release PRs. For PRs that trigger other workflows, configure the `RELEASE_PLEASE_TOKEN` secret; otherwise allow GitHub Actions to create pull requests.

Review and merge the PR. The push to `main` creates the `vX.Y.Z` tag and GitHub Release, builds the tagged Linux archive, attaches it with `SHA256SUMS`, and calls the container workflow directly. To repair an incomplete release, dispatch **Release** on `main` with its tag. Previously uploaded archives are reused, not replaced.

The container job verifies the Linux archive and checks `/api/health` before pushing the version tag to GHCR. Set package visibility to public for anonymous pulls.

## HTTP API

Register with `POST /api/users` and send the returned token as `Authorization: Bearer <token>` on authenticated requests. Registration, stats, agent display names, health, and the dashboard are public. A PIN lets another registered user join the room and read its history. Use this demo on a trusted network.

| Endpoint | Description |
|---|---|
| `POST /api/users` | Send `name` and an optional `portrait`. Returns the user and token. |
| `POST /api/profile` | Update `name`, `portrait` or both. Other users who share a room with you receive a `profile` event. |
| `GET /api/rooms` | Your rooms, most recently active first. `lastSeq - readSeq` gives the unread count. |
| `POST /api/rooms` | Send `name` and an optional `picture`. Returns the room with its PIN, or 503 when no PIN is free. |
| `POST /api/rooms/{pin}/join` | Joins the room with that PIN. 404 if there is no such room. |
| `POST /api/rooms/{pin}/leave` | Leaves the room. The owner gets 403. |
| `DELETE /api/rooms/{pin}` | Deletes the room along with its messages and photos. Anyone but the owner gets 403. |
| `GET /api/rooms/{pin}/messages?before=&limit=` | A page of messages, oldest first, and whether older ones exist |
| `POST /api/rooms/{pin}/messages` `{"text"}` | Posts a message |
| `POST /api/rooms/{pin}/read` `{"seq"}` | Marks the room read up to `seq` |
| `POST /api/rooms/{pin}/media` | Posts a photo message. The request body is the image itself (JPEG, PNG, GIF or WebP, 8 MiB at most). |
| `GET /api/media/{id}` | Returns a photo. Only members of its room can fetch it. |
| `GET /api/events` | Server-sent event stream with `message`, `joined`, `left`, `deleted` and `profile` events and a ping every 20 s |
| `GET /api/machine-room` | Machine key bearer (not a user token). Returns the machine room's name and phone PIN. |
| `GET /api/stats` | `online`: distinct users with open event streams; `mcpRequests`: authenticated MCP POSTs since startup; `rooms`: current rooms; `messages` and `mediaBytes`: lifetime totals. |
| `GET /api/agents` | Display names of initialized MCP sessions, one entry per session. Closing a session removes it; a client that exits without closing can remain listed for 24 hours. |
| `GET /api/health` | `{"status":"ok"}` |

Portraits are `gem` (default), `moon`, `ring`, `bloom`, `pair` and `arch`. Room pictures are `leaf` (default), `trio`,
`hill`, `door`, `stripes` and `fan`. Anything else returns 400.

## Support and license

See [Contributing](CONTRIBUTING.md) for development checks. Report sample issues through [elide.help](https://elide.help/docs/reporting-issues). For vulnerabilities, follow [the security policy](SECURITY.md) instead.

Relay code is available under [Apache-2.0](LICENSE-APACHE) or [MIT](LICENSE-MIT), at your option. The bundled Bricolage Grotesque and Figtree fonts retain their [SIL Open Font Licenses](web/src/assets/fonts/).
