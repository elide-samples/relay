# Shared mobile UI

Both mobile apps render [`RelayApp`](src/commonMain/kotlin/dev/elide/relay/ui/App.kt). The rest of `src/commonMain/kotlin/dev/elide/relay/ui/` is split into packages:

| Package | Contents |
|---|---|
| [`model`](src/commonMain/kotlin/dev/elide/relay/ui/model/) | API types, event decoding and the small helpers for previews, unread counts and message grouping |
| [`state`](src/commonMain/kotlin/dev/elide/relay/ui/state/) | [`RelayStore`](src/commonMain/kotlin/dev/elide/relay/ui/state/Store.kt) with navigation, room state, event handling and the outgoing message queue |
| [`platform`](src/commonMain/kotlin/dev/elide/relay/ui/platform/) | The [`Host`](src/commonMain/kotlin/dev/elide/relay/ui/platform/Host.kt) interface and the generated notification sounds |
| [`theme`](src/commonMain/kotlin/dev/elide/relay/ui/theme/) | Colours, type, shadows and the surface modifiers |
| [`components`](src/commonMain/kotlin/dev/elide/relay/ui/components/) | Buttons, inputs, sheets, icons and portraits |
| [`screens`](src/commonMain/kotlin/dev/elide/relay/ui/screens/) | One file per screen |

`Host` is the interface each platform implements. The store decides when to send a request, open the event stream or post a notification, and the [Android](../android/) and [iOS](../ios/) hosts do the actual work. They also store the identity, pick and decode photos, play sounds and format times. Host callbacks have to arrive on the main thread. `decodeImage` gets called from background threads, so it needs to be thread-safe.

The UI builds as an Android AAR and, on Apple silicon macOS, an iOS library. To try a screen, start the server and either mobile host as described in [Connect a phone](../docs/phones.md#emulator-and-simulator). For changes to event decoding, unread counts, or message ordering, run the shared [tests](src/commonTest/kotlin/dev/elide/relay/ui/) without a device:

```sh
# From the workspace root
elide build ui:jvm-test
```
