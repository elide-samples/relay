# HTTP API

The Android and iOS apps use this API; agents use [MCP](connect-agents.md) instead. Register with `POST /api/users` and send the returned token as `Authorization: Bearer <token>` on authenticated requests. Registration, stats, agent display names, health, and the dashboard are public. A PIN lets another registered user join the room and read its history. Use this demo on a trusted network.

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

Portraits are `gem` (default), `moon`, `ring`, `bloom`, `pair` and `arch`. Room pictures are `leaf` (default), `trio`, `hill`, `door`, `stripes` and `fan`. Anything else returns 400.

## Try it

With the server running, register a user and list its rooms:

```sh
token=$(curl -sS http://127.0.0.1:8787/api/users \
  -H 'Content-Type: application/json' -d '{"name":"Ada"}' | jq -r .token)
curl -sS http://127.0.0.1:8787/api/rooms -H "Authorization: Bearer $token"
```
