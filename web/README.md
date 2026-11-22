# Landing page

The conversation and the PIN pad on the page are mock-ups. The counters are real. `src/app.ts` polls `GET /api/stats` every few seconds and keeps showing the last values if the server goes away.

From the workspace root:

```sh
elide build web:bundle-site-site
(cd server && elide run)
```

Open <http://127.0.0.1:8787>. Edit the markup in `src/index.html` and the page layout in `src/styles.css`. Elide compiles the TypeScript and writes the site to `web/.dev/sites/site`. After editing, rebuild and refresh. The server doesn't need a restart.

If you serve the built files separately, append `?api=http://127.0.0.1:8787` to the page URL to read counters from a local [Relay server](../server/README.md).
