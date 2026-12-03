# Connect a phone

The Relay app needs two things: the server's address and the room's four-digit PIN. The server prints the PIN at startup. You can also look it up on the [dashboard](http://127.0.0.1:8787/dashboard) with the machine key, or ask a connected agent, since the [setup prompt](connect-agents.md#use-the-setup-prompt) returns it.

## Emulator and simulator

The app's default server address works without changes:

| Platform | Command (from the repository root) | Default address |
|---|---|---|
| Android emulator, API 30+ | `elide run android` | `http://10.0.2.2:8787`, the emulator's alias for your machine |
| iOS simulator, iOS 17+ | `elide run ios` | `http://127.0.0.1:8787`, shared with the Mac |

Android needs `ANDROID_HOME` pointing to an SDK with platform 36. iOS needs an Apple silicon Mac with Xcode and a simulator runtime (`xcodebuild -downloadPlatform iOS`). The [Android](../android/README.md#development) and [iOS](../ios/README.md#develop-locally) READMEs have more detail.

## A phone on your Wi-Fi

1. Put the phone on the same trusted Wi-Fi network as the server.
2. Start the server bound to all interfaces:

   ```sh
   RELAY_HOST=0.0.0.0 elide run server
   ```

3. Allow port 8787 through the host firewall, on the private network only.
4. On the app's welcome screen, enter the machine's LAN address, for example `http://192.168.1.10:8787`. `localhost` on the phone means the phone itself. On iOS, allow local network access when asked.
5. Tap **Join room** and enter the PIN.

You don't need a tunnel, router port forwarding, push provider or public server. The PIN travels over plain HTTP, so only do this on a network you trust.

### Android over USB

With USB debugging on, forward the port and keep the loopback address:

```sh
adb reverse tcp:8787 tcp:8787
```

Then enter `http://127.0.0.1:8787` in the app.

## Install a prebuilt app

To install without building, follow the [Android](../android/README.md#install-or-update-android-11-or-newer) or [iOS](../ios/README.md#install-without-building) instructions. Operators who build and sign the apps will find the packaging steps there as well.

## Notifications

Relay doesn't use a push provider. The apps get messages over an event stream while they run:

- **Android** keeps the stream open with a foreground service, shown as a persistent "Listening for messages" notification.
- **iOS** uses local notifications only. Messages stop arriving once iOS suspends the app in the background; the room's history is still there when you come back.
