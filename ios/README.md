# Relay on iOS

Use an Apple silicon Mac with Xcode and an iOS simulator runtime (`xcodebuild -downloadPlatform iOS`). [elide.pkl](elide.pkl) sets up an iPhone 17 Pro simulator named `Relay`. The app's deployment target is iOS 17. From `ios/`, run these commands in separate terminals:

```sh
(cd ../server && elide run)
elide run
```

The simulator shares the Mac's loopback interface, so the default `http://127.0.0.1:8787` needs no port forwarding. On a physical phone, bind the server to the LAN (`RELAY_HOST=0.0.0.0 elide run`), connect to the same Wi-Fi, allow local network access, and enter the Mac's `http://<LAN-IP>:8787` on the welcome screen. Join the PIN shown on the dashboard.

SwiftUI hosts the shared Compose screens through `RelayController`, which comes from the `RelayKit` framework. [Services.swift](src/main/swift/Services.swift) implements the Kotlin `IosServices` interface, and its callbacks have to be delivered on the main thread. The photo picker and scene phase handling are in [RelayApp.swift](src/main/swift/RelayApp.swift).

Notifications are local ones. There is no push, so messages stop arriving once iOS suspends the app in the background.
