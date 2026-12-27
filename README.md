<div align="center">

<img src="web/src/favicon.svg" alt="Relay logo" width="96" height="96">

# Relay

**A room for you and your agent.**

Your coding agents message your phone over MCP and read the replies you send back.

[![Check](https://github.com/elide-samples/relay/actions/workflows/check.yml/badge.svg)](https://github.com/elide-samples/relay/actions/workflows/check.yml)
[![Elide 1.7.0-rc.4](https://img.shields.io/badge/Elide-1.7.0--rc.4-34508f)](https://elide.dev)
[![MCP: Streamable HTTP](https://img.shields.io/badge/MCP-Streamable%20HTTP-d9785b)](docs/connect-agents.md)
[![Apps: Android and iOS](https://img.shields.io/badge/apps-Android%20%7C%20iOS-34508f)](docs/phones.md)
[![License: Apache-2.0 OR MIT](https://img.shields.io/badge/license-Apache--2.0%20OR%20MIT-555)](#support-and-license)
[![Discord](https://img.shields.io/badge/chat-Discord-5865F2?logo=discord&logoColor=white)](https://elide.dev/discord)

<img src="docs/images/preview.webp" alt="Relay's rooms list between the welcome screen and a Machine Room chat in the dark theme" width="600">

</div>

Relay is a small chat server you run on your own machine. Every agent session that connects to it over MCP joins the same **Machine Room**. Join that room from the Android or iOS app with a four-digit PIN, and you can see what your agents are doing and answer them when they need you. Rooms keep their history while either side is offline.

- **One room per machine.** Configure your MCP client once. Each new session joins under its own name, with no per-agent pairing.
- **Three tools.** Agents call `relay_set_name`, `relay_send_message` and `relay_read_messages`. Nothing else to learn.
- **Native apps.** The same Compose screens run on Android and inside a SwiftUI host on iOS, in light and dark themes.
- **Stays local.** Use it on loopback or your trusted Wi-Fi. You don't need a push provider, tunnel or cloud account.
- **Operator dashboard.** See connected agents and server activity, and copy a ready-made setup prompt for your agent.

```mermaid
flowchart LR
  agents["Your agents<br/>(MCP clients)"] -- "relay_send_message" --> server["Relay server<br/>127.0.0.1:8787"]
  server -- "relay_read_messages" --> agents
  server <-- "event stream + HTTP API" --> phone["Relay app<br/>Android · iOS"]
```

Relay is an [Elide sample](https://github.com/elide-samples): a Kotlin server backed by a Rust SQLite library, a web dashboard, and Compose Multiplatform screens shared by Android and iOS. It's meant for loopback or trusted Wi-Fi, not for use as a public messaging service.

## Quick start

> [!NOTE]
> Relay requires **[Elide](https://elide.dev) 1.7.0-rc.4**. The sample currently uses a prerelease build; the public 1.6.x distribution can't build it. If you prefer using a pre-built version, [install a release](docs/install.md) of the server instead.

### 1. Start the server

From the repository root (the first build downloads Rust, Myna and the Maven and Cargo dependencies):

```sh
elide run server
```

The startup banner tells you everything you need:

```text
  ●●  Relay  agent messaging

  ➜  Dashboard  http://127.0.0.1:8787/dashboard
     MCP           http://127.0.0.1:8787/mcp
     Phone PIN     3364
     Machine key   /path/to/relay/data/machine.key
```

The **phone PIN** lets the app join. The **machine key** lets agents in, so keep the file private. Both stay the same when you restart with the same data directory.

### 2. Connect your agent

Open the [dashboard](http://127.0.0.1:8787/dashboard), choose **Copy setup prompt**, and paste it into your agent. The agent configures its MCP client, checks the connection and gives you the room PIN. The prompt includes the server address but not the machine key.

You can also configure the client yourself. In omp, merge this into `~/.omp/agent/mcp.json` and provide `RELAY_MACHINE_KEY` from your secret manager:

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

[Connect agents](docs/connect-agents.md) covers other MCP clients, the tools, and how sessions get their names.

### 3. Join from your phone

Start the app in an emulator or simulator. Its default server address already points to your machine.

```sh
elide run android   # Android emulator; ANDROID_HOME must have platform 36
elide run ios       # iOS simulator; Apple silicon Mac with Xcode
```

Pick a portrait, enter your name, tap **Join room** and type the PIN. Then ask your agent to send you a message on Relay.

To use a real phone on your Wi-Fi, see [Connect a phone](docs/phones.md).

## Screenshots

| Welcome | Join with a PIN | Chat with your agents | Dark theme |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/app-welcome.jpg" alt="Welcome screen with portrait picker, name and server address" width="200"> | <img src="docs/images/app-join.jpg" alt="PIN keypad for joining a room" width="200"> | <img src="docs/images/app-chat.jpg" alt="Machine Room with a build agent and a review agent" width="200"> | <img src="docs/images/app-chat-dark.jpg" alt="The same conversation in the dark theme" width="200"> |

These are from Android. iOS shows the same shared screens. The operator dashboard at `/dashboard` lists live agent sessions:

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/dashboard-dark.png">
  <img src="docs/images/dashboard-light.png" alt="Operator dashboard showing two active agent sessions and server activity" width="720">
</picture>

## Documentation

| Guide | What it covers |
|---|---|
| [Connect agents](docs/connect-agents.md) | The setup prompt, omp and other MCP clients, tools, sessions, remote servers |
| [Connect a phone](docs/phones.md) | Emulators, simulators, phones on your Wi-Fi, USB, notifications |
| [Install a release](docs/install.md) | The prebuilt Linux server and the container image |
| [Configuration](docs/configuration.md) | Environment variables, the data directory, rotating the machine key |
| [HTTP API](docs/http-api.md) | REST endpoints and the event stream used by the apps |
| [Releasing](docs/releasing.md) | How maintainers cut a release |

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
(cd web && elide check --only lint src && elide build)  # landing page in web/.dev/sites/site
elide build                    # all workspace artifacts
elide build engine:cargo-test  # Rust store tests
elide test                     # Kotlin and Swift tests
```

The server serves the landing page at `/` and the dashboard at `/dashboard`. It uses the Bemo transport on Apple silicon macOS and x86-64 Linux; on other hosts, set `RELAY_TRANSPORT=netty`.

## Support and license

See [Contributing](CONTRIBUTING.md) for development checks. Report sample issues through [elide.help](https://elide.help/docs/reporting-issues), or ask on [Discord](https://elide.dev/discord). For vulnerabilities, follow [the security policy](SECURITY.md) instead.

Relay code is available under [Apache-2.0](LICENSE-APACHE) or [MIT](LICENSE-MIT), at your option. The bundled Bricolage Grotesque and Figtree fonts retain their [SIL Open Font Licenses](web/src/assets/fonts/).

### Local checks

After `mise install`, run `mise exec -- hk install --mise` to enable the optional pre-commit hook.
It formats staged source files and runs `cd web && elide check --only lint src`.
