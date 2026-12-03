# Relay on Android

## Install or update (Android 11 or newer)

Get `relay-android-<version>-<code>.apk` from your Relay operator. Open it on the phone, allow **Install unknown apps** for the app opening the file if prompted, then tap **Install**. You can turn that permission off afterward. No SDK, Elide, account, or checkout is needed. If using USB debugging instead: `adb install -r path/to/relay-android-<version>-<code>.apk`.

Open Relay, enter your operator's server URL, and join with the dashboard PIN. `localhost` on the phone means the phone, not the server. For a trusted LAN use the server's LAN address; don't send the PIN over plain HTTP on an untrusted network.

Install a newer APK from the same operator over the existing app to keep your data. Android won't replace an app signed with another key (including a development build); uninstalling the old app erases its local data.

## Package a release (operator only)

Use the project's Elide toolchain, a JDK and an Android SDK with platform 36, build-tools 36.0.0 and command-line tools installed. Set `ANDROID_HOME` to that SDK. Use an existing private release keystore **outside the checkout**. On the first release only, if you don't have one, create it with `keytool -genkeypair -keystore /secure/path/relay.p12 -storetype PKCS12 -alias relay -keyalg RSA -keysize 3072 -validity 10000` and follow the password prompts. Back it up securely. Never give the keystore or passwords to APK recipients.

From the repository root:

```sh
export RELAY_ANDROID_KEYSTORE=/secure/path/relay.p12
export RELAY_ANDROID_KEY_ALIAS=relay
# Supply RELAY_ANDROID_STORE_PASSWORD in the environment from your secret manager.
# Set RELAY_ANDROID_KEY_PASSWORD too if the private key has a different password.
scripts/package-android.sh 1.0.0 1
```

Distribute `dist/relay-android-1.0.0-1.apk`, not the unsigned intermediate under `.dev/`. The script verifies the signature and prints the signer's SHA-256 certificate fingerprint. Record it with the first release and compare it on every update. Always sign with the **same key**, keep the application ID `dev.elide.relay.app`, and increase the integer version code for every release (up to 2100000000). The version name is the user-facing label.

## Development

Set `ANDROID_HOME` to an Android SDK with platform 36 installed. Use an emulator running API 30 or newer. From `android/`, run these commands in separate terminals:

```sh
(cd ../server && elide run)
elide run --emulator
```

The emulator reaches the development machine at `http://10.0.2.2:8787`. On a physical phone, bind the server to the LAN (`RELAY_HOST=0.0.0.0 elide run`), connect to the same Wi-Fi, and enter the machine's `http://<LAN-IP>:8787` on the welcome screen. For USB instead, run `adb reverse tcp:8787 tcp:8787` and enter `http://127.0.0.1:8787`. Join the PIN shown on the server dashboard.

The photo picker and notification permission launchers are registered in `MainActivity`. The activity and `RelayService` share one store, so the event stream stays up when the activity is recreated. There is no push provider. The persistent "Listening for messages" notification is the foreground service that keeps that stream open.

To inspect a seeded screen without setting up a room, launch a [preview](src/main/kotlin/dev/elide/relay/app/Previews.kt) after installing the app:

```sh
adb shell am start -n dev.elide.relay.app/androidx.compose.ui.tooling.PreviewActivity --es composable dev.elide.relay.app.PreviewsKt.ChatPreview
```

To get a photo into the emulator's picker, push a file to it and have the media scanner index it. From the directory containing `photo.jpg`:

```sh
adb push photo.jpg /sdcard/Pictures/
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/photo.jpg
```
