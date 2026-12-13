# Eversolo Knob Bridge

Native Java Android app designed for Eversolo DMP-A6 Android 11. Detects `bob: phone KEYCODE_VOLUME_UP` and `DOWN` from local logcat and publishes clockwise/counterclockwise to MQTT. No changes to the Eversolo firmware. The app has been verified publishing MQTT events and controlling receiver volume through Home Assistant. Reboot and vendor standby behavior still require device-specific verification.

## Build

Open this directory in Android Studio (JDK 17; Android SDK 34, Gradle 8.7 / AGP 8.5.2). Sync, then use Build > Build APK(s), or run `gradle :app:assembleDebug` with Gradle 8.7 installed and the Android SDK configured. Output: `app/build/outputs/apk/debug/app-debug.apk`. No Gradle wrapper is included. GitHub Actions builds a persistently signed release APK and publishes it to GitHub Releases after a successful build on main. Download the versioned APK from Releases. Local debug builds use a separate signing key.

### One-time signing setup (repository owner)

On a trusted local machine with JDK and GitHub CLI installed, generate a private PKCS12 keystore. Choose a strong password and keep an encrypted offline backup of the file and password. Do not commit the keystore.

```sh
keytool -genkeypair -storetype PKCS12 -keystore eversolo-knob-bridge.p12 -alias eversolo-knob-bridge -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Eversolo Knob Bridge"
base64 < eversolo-knob-bridge.p12 | tr -d '\n' | gh secret set ANDROID_KEYSTORE_BASE64 --repo torandreroland/eversolo-knob-bridge
gh secret set ANDROID_KEYSTORE_PASSWORD --repo torandreroland/eversolo-knob-bridge
```

Enter the same keystore password when prompted by the last command. Run **Build Android APK** again on main after both secrets are configured. Missing secrets intentionally fail the build instead of publishing an APK signed with a temporary key. The signing key is restored only into runner temporary storage and removed after the build. Keep the key unchanged for all future versions, and increment both versionCode and versionName for new releases.

**Migration from v0.1.0:** the original APK was debug-signed. Android will not install a release signed by a different key over it. Record MQTT settings first, uninstall the old app, install the signed release, grant READ_LOGS again, and configure the bridge. Future releases with the same signing key can be upgraded with `adb install -r` without losing settings. MQTT discovery may create a new device after the one-time reinstall because the installation ID is regenerated.

Starting with v0.1.3, an in-place APK update triggers Android's MY_PACKAGE_REPLACED broadcast and automatically restores the foreground bridge service if it was enabled, the broker is configured and READ_LOGS is still granted. This is independent of the automatic reboot startup preference. If Stop bridge was selected, the service stays stopped. Do not force-stop or uninstall before a normal signed update; force-stopped packages and vendor startup restrictions may prevent broadcast delivery. Verify automatic restart on the device.

## Install and configure

1. With the existing Wi-Fi ADB connection active, run `adb install -r eversolo-knob-bridge-v0.1.3.apk`.
2. Run `adb shell pm grant no.knobbridge.eversolo android.permission.READ_LOGS`.
3. Open **Eversolo Knob Bridge** from the launcher or Activity Launcher, or run `adb shell am start -n no.knobbridge.eversolo/.MainActivity`.
4. Enter the broker hostname/IP, port (1883 or 8883 for TLS), username/password if required, and topic. Enable discovery/boot options as desired. Tap **Save & start bridge**.
5. Confirm the status changes to Connected. Rotate the knob both ways; counters should increment. Keep passthrough enabled. Confirm the actual messages using MQTT Explorer or `mosquitto_sub` (with your normal broker authentication).
6. Switch to Ethernet and verify operation with Wi-Fi and ADB disconnected. Reboot and verify the service starts. Android force-stop prevents boot delivery until the app is launched again; vendor power management may also interfere.

## MQTT

Default topic: `eversolo/dmp-a6/knob`. Plain payload: `clockwise` or `counterclockwise`. QoS 0, retain false, deliberately discard offline or stale events (1.5 seconds), bounded queue. Discovery publishes retained configuration to `homeassistant/device_automation/<installation-id>/<direction>/config`. The broker ACL must allow these topics when discovery is enabled; otherwise disable discovery and configure the automation manually. Discovery uses the conventional default `homeassistant` prefix. A stable installation ID identifies the device.

Example Home Assistant automation (paste in YAML editor; receiver entity can be changed):

```yaml
alias: Eversolo Knob Controls Receiver
triggers:
  - trigger: mqtt
    topic: eversolo/dmp-a6/knob
    payload: clockwise
    id: up
  - trigger: mqtt
    topic: eversolo/dmp-a6/knob
    payload: counterclockwise
    id: down
conditions:
  - condition: state
    entity_id: media_player.living_room_receiver
    state:
      - 'on'
      - idle
      - playing
      - paused
      - buffering
actions:
  - action: "{{ 'media_player.volume_up' if trigger.id == 'up' else 'media_player.volume_down' }}"
    target:
      entity_id: media_player.living_room_receiver
mode: queued
max: 10
```

Consider adding a receiver-input condition and maximum volume guard to avoid undesired adjustments. Test at low listening volume. Use a dedicated MQTT user with minimal publish permissions; MQTT is unencrypted without TLS. TLS uses the platform trust store and hostname verification; self-signed certificates are not supported by the UI. Password is stored in app-private preferences (not hardware-backed encrypted); backup is disabled. The app reads broad Android log permission but only parses the exact two messages and sends direction strings. Logs may also contain matching volume commands from other sources; physical knob exclusivity cannot be guaranteed. Firmware changes may alter the log format or behavior. No historical logs are uploaded. No online telemetry. The counters are in-memory and reset after process death.

## Parser test

```
javac -d /tmp/knobtest app/src/main/java/no/knobbridge/eversolo/LogEvent.java tests/LogEventTest.java
java -cp /tmp/knobtest no.knobbridge.eversolo.LogEventTest
```
