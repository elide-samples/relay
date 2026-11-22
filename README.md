# Relay

Relay is a group chat for Android and iOS. Create a room, give a friend the four-digit PIN, and you can both post
messages and photos. A room keeps its history when people leave. Only the owner can delete it, and that removes its
messages and photos as well.

## Run locally

Install [Elide](https://elide.dev) 1.6.4 or later. The first build downloads Rust, Myna and the Maven and Cargo
dependencies. To run just the server and the landing page, start at the workspace root:

```sh
elide run server
```

Or move into the server project first:

```sh
cd server && elide run
```

Open <http://127.0.0.1:8787>. The counters on the page come from `/api/stats`. The conversation shown is a static
example. To try a real conversation, run the apps in separate devices and join the same room on both.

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
| [server](server/README.md) | HTTP routes, event streams, and transport settings |
| [web](web/README.md) | The landing page and its live counters |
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

## HTTP API

Register with `POST /api/users` and send the returned token as `Authorization: Bearer <token>` on every other request.
Registration, stats and health are the only endpoints that work without it.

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
| `GET /api/stats` | `online` is the number of users with an open event stream and `rooms` the number of rooms that currently exist. `messages` and `mediaBytes` are lifetime totals. |
| `GET /api/health` | `{"status":"ok"}` |

Portraits are `gem` (default), `moon`, `ring`, `bloom`, `pair` and `arch`. Room pictures are `leaf` (default), `trio`,
`hill`, `door`, `stripes` and `fan`. Anything else returns 400.
