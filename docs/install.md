# Install a release

Releases include a prebuilt server for **x86-64 GNU/Linux** and a matching container image. Neither needs Elide or Java. On other platforms, [run from source](../README.md#quick-start). The Android and iOS apps are built from source too; see [Connect a phone](phones.md#install-a-prebuilt-app).

## Linux archive

1. Download `relay-server-<version>-linux-x86_64.tar.gz` and `SHA256SUMS` from the same [GitHub Release](https://github.com/elide-samples/relay/releases).
2. Check the archive against its entry:

   ```sh
   grep linux-x86_64.tar.gz SHA256SUMS | sha256sum --check
   ```

3. Extract it in a directory you own and start the launcher:

   ```sh
   tar -xzf relay-server-*-linux-x86_64.tar.gz
   ./relay-server/bin/relay
   ```

Open <http://127.0.0.1:8787>. Stop the server with Ctrl-C. For phones on your trusted Wi-Fi, start it with `RELAY_HOST=0.0.0.0`.

The launcher keeps rooms, media and the machine key outside the installation, in `${XDG_DATA_HOME:-$HOME/.local/share}/relay`. To upgrade, stop the old server and start the new one as the same user. See [Configuration](configuration.md) to choose another location.

## Container (linux/amd64)

Once a release image is published, replace `vX.Y.Z` with its release tag:

```sh
docker run --name relay -p 127.0.0.1:8787:8787 -v relay-data:/data ghcr.io/elide-samples/relay:vX.Y.Z
```

The container stores its data in `/data`; reuse the volume across upgrades. For phones on your trusted Wi-Fi, replace `127.0.0.1` with the host's LAN address.

`docker logs relay` shows the startup banner with the phone PIN. The machine key is at `/data/machine.key` inside the container. Copy it straight into your secret store rather than into a shared file.
