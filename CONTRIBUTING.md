# Contributing to Relay

Follow the [Code of Conduct](CODE_OF_CONDUCT.md). Report bugs through [elide.help](https://elide.help/docs/reporting-issues); report vulnerabilities [privately](SECURITY.md). Keep machine keys, phone PINs, room histories and signing credentials out of reports.

Use the Elide toolchain in the [source build instructions](README.md#run-from-source). From the workspace root, the server checks are:

```sh
elide build engine:cargo-test engine:jvm-test server:relay
RELAY_TEST_BINARY="$PWD/server/.dev/artifacts/install/relay/bin/relay" python3 server/tests/test_mcp.py
```

The integration tests use temporary rooms and a separate local server. For mobile changes, also run `elide build ui:jvm-test android:app` with the Android SDK installed, or `elide run ios` on Apple silicon with Xcode and an iOS simulator. Describe the change and the checks you ran in the pull request. Use [Conventional Commits](https://www.conventionalcommits.org/) for release notes.

Unless explicitly stated otherwise, contributions are licensed under Apache-2.0 or MIT, at the recipient’s option, without additional terms.
