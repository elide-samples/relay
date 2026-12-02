# Relay on iOS

## Install without building

**Simulator (Apple silicon Mac):** install Xcode and an iOS simulator runtime, start an iPhone simulator running iOS 17 or newer, and get `relay-ios-simulator-arm64.zip` from your Relay operator. In the download directory:

```sh
ditto -x -k relay-ios-simulator-arm64.zip .
xcrun simctl install booted Relay.app
xcrun simctl launch booted relay.app
```

If more than one simulator is booted, replace `booted` with its UDID from `xcrun simctl list devices`. Neither source code nor Elide is needed.

**Physical iPhone (iOS 17+):** the simulator ZIP will not run on a phone. For an ad hoc release, give the operator your device UDID before they provision the build. Install their signed `relay-iphone.ipa` using Apple Configurator on a paired Mac; only devices in that profile can install it. For TestFlight, use the operator’s invitation after they have uploaded and distributed the build through App Store Connect. An App Store export is not a sideloadable IPA.

## Package a release (maintainer)

On an Apple silicon Mac with Xcode selected and the project's Elide installed, from the repository root:

```sh
scripts/package-ios.sh simulator     # dist/relay-ios-simulator-arm64.zip
scripts/package-ios.sh device-check  # compile/archive for iPhoneOS without signing
```

Device builds additionally require Python 3, curl and first-build access to Google Maven and Maven Central. Elide builds only for Simulator. The device packager uses its resolved compiler arguments and the matching `ios_arm64` library variants to recompile both Kotlin modules, then archives the Swift app with Xcode and embeds the device-native `RelayKit.framework`.

To export a signed IPA, install the Apple Distribution identity **with its private key** in the build account’s keychain and the corresponding unexpired distribution profile for your team and explicit app ID. For ad hoc testing, the profile must include the receiving devices. Set these variables to your actual signing configuration:

```sh
export RELAY_IOS_TEAM='YOUR_TEAM_ID'
export RELAY_IOS_BUNDLE_ID='com.example.relay'
export RELAY_IOS_PROFILE='Registered Relay Devices'
export RELAY_IOS_IDENTITY='Apple Distribution'
export RELAY_IOS_VERSION=1.0 RELAY_IOS_BUILD=1
scripts/package-ios.sh device        # dist/relay-iphone.ipa
```

Keep the bundle identifier and team stable for upgrades and increase the build number for each release. The default export method is `release-testing` (ad hoc). For a local App Store Connect export, select the App Store distribution profile and set `RELAY_IOS_METHOD=app-store-connect`. The script never uploads, creates profiles or registers devices. There is no signed download until an operator signs and distributes one.

## Develop locally

Use an Apple silicon Mac with Xcode and an iOS simulator runtime (`xcodebuild -downloadPlatform iOS`). [elide.pkl](elide.pkl) sets up an iPhone 17 Pro simulator named `Relay`. The app's deployment target is iOS 17. From `ios/`, run these commands in separate terminals:

```sh
(cd ../server && elide run)
elide run
```

The simulator shares the Mac's loopback interface, so the default `http://127.0.0.1:8787` needs no port forwarding. On a physical phone, bind the server to the LAN (`RELAY_HOST=0.0.0.0 elide run`), connect to the same Wi-Fi, allow local network access, and enter the Mac's `http://<LAN-IP>:8787` on the welcome screen. Join the PIN shown on the dashboard.

SwiftUI hosts the shared Compose screens through `RelayController`, which comes from the `RelayKit` framework. [Services.swift](src/main/swift/Services.swift) implements the Kotlin `IosServices` interface, and its callbacks have to be delivered on the main thread. The photo picker and scene phase handling are in [RelayApp.swift](src/main/swift/RelayApp.swift).

Notifications are local ones. There is no push, so messages stop arriving once iOS suspends the app in the background.
