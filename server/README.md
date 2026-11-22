# Relay server

From `server/`, run `elide run`. The API listens on `http://127.0.0.1:8787` by default. Bemo, the default Netty transport, ships native libraries for Apple silicon macOS and x86-64 GNU/Linux. On other hosts, run `RELAY_TRANSPORT=netty elide run` and the server uses NIO.

With the server running, register a user from a second terminal (any directory):

```sh
curl -sS http://127.0.0.1:8787/api/users \
  -H 'Content-Type: application/json' -d '{"name":"Ada"}'
```

Use the returned token as `Authorization: Bearer <token>` for room and event requests. See the [HTTP API](../README.md#http-api) for endpoints.

`RELAY_HOST` and `RELAY_PORT` override the bind address and port. `RELAY_DATA` sets the storage directory, which is `data/` under the working directory by default. To serve the landing page at `/`, run `elide build web:bundle-site-site` from the workspace root before starting the server, or set `RELAY_WEB` to an existing site directory. The API works without it.
