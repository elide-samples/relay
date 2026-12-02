# Relay on Android

Set `ANDROID_HOME` to an Android SDK with platform 36 installed. Use an emulator running API 30 or newer. From `android/`, run these commands in separate terminals:

```sh
(cd ../server && elide run)
elide run --emulator
```

The emulator reaches the development machine at `http://10.0.2.2:8787`. On a physical phone, bind the server to the LAN (`RELAY_HOST=0.0.0.0 elide run`), connect to the same Wi-Fi, and enter the machine's `http://<LAN-IP>:8787` on the welcome screen. For USB instead, run `adb reverse tcp:8787 tcp:8787` and enter `http://127.0.0.1:8787`. Join the PIN shown on the server dashboard.

The photo picker and notification permission launchers are registered in `MainActivity`. The activity and `RelayService` share one store, so the event stream stays up when the activity is recreated. There is no push provider. The persistent "Listening for messages" notification is the foreground service that keeps that stream open.

To inspect a seeded screen without setting up a room, launch a [preview](src/main/kotlin/relay/app/Previews.kt) after installing the app:

```sh
adb shell am start -n relay.app/androidx.compose.ui.tooling.PreviewActivity --es composable relay.app.PreviewsKt.ChatPreview
```

To get a photo into the emulator's picker, push a file to it and have the media scanner index it. From the directory containing `photo.jpg`:

```sh
adb push photo.jpg /sdcard/Pictures/
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/photo.jpg
```
