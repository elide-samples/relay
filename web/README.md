# Relay landing page

The [Relay server](../server/README.md) includes this page at `/` and serves its operator dashboard at `/dashboard`. The landing page illustrates a machine-room conversation; it does not show live messages.

## Build and preview

From the Relay workspace root, with [Elide](https://elide.dev) installed:

```sh
elide build web:bundle-site-site
python3 -m http.server 8000 --bind 127.0.0.1 --directory web/.dev/sites/site
```

Open <http://127.0.0.1:8000>. Edit `web/src/index.html` for content, `web/src/styles.css` for layout, or `web/src/app.js` for the theme toggle. Rebuild and refresh to see changes.

## Deploy

Publish the contents of `web/.dev/sites/site/` together. If hosting separately, point the dashboard link to your Relay server; a static host cannot provide the operator API.
