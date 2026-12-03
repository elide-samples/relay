# Releasing

This page is for maintainers. Releases publish the Linux x86-64 server archive, its `SHA256SUMS`, and a container image on GHCR.

## Cut a release

1. Run the **Release** workflow on `main` with the tag field empty. Release Please uses the conventional commits since the last release to open or update a PR with the next `.version` and changelog. Ordinary pushes don't open release PRs.
2. Review and merge the PR. The push to `main` creates the `vX.Y.Z` tag and GitHub Release, builds the tagged Linux archive, attaches it with `SHA256SUMS`, and calls the container workflow.
3. The container job verifies the Linux archive and checks `/api/health` before pushing the version tag to GHCR. Set the package visibility to public for anonymous pulls.

For release PRs to trigger other workflows, configure the `RELEASE_PLEASE_TOKEN` secret; otherwise allow GitHub Actions to create pull requests.

## Repair a release

Dispatch **Release** on `main` with the existing tag. Archives that were already uploaded are reused, not replaced.

## Other packages

The workflows don't build the apps or other server platforms. Package them locally:

| Package | Instructions |
|---|---|
| Server for another host | [server README](../server/README.md#build-from-source) (`scripts/package-server.sh`) |
| Signed Android APK | [Android README](../android/README.md#package-a-release-operator-only) (`scripts/package-android.sh`) |
| iOS simulator build or signed IPA | [iOS README](../ios/README.md#package-a-release-maintainer) (`scripts/package-ios.sh`) |
