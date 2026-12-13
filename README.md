# Eversolo Knob Bridge (0.1.0)

Native Java Android app designed for Eversolo DMP-A6 Android 11. Detects `bob: phone KEYCODE_VOLUME_UP` and `DOWN` from local logcat and publishes clockwise/counterclockwise to MQTT. No changes to the Eversolo firmware. The Android app is not yet built or tested on hardware; the pure Java log parser has a small passing unit test.

## Build

Open this directory in Android Studio (JDK 17; Android SDK 34, Gradle 8.7 / AGP 8.5.2). Sync, then use Build > Build APK(s), or run `gradle :app:assembleDebug` with Gradle 8.7 installed and the Android SDK configured. Output: `app/build/outputs/apk/debug/app-debug.apk`. No Gradle wrapper is included. Alternatively, push the project contents (including `.github/workflows/build.yml`) to a private GitHub repository and run **Build Android APK** in Actions, then download the APK artifact. Debug signing keys may change between clean CI runs; an upgrade may require uninstalling the previous version and granting permission again. Use a stable private signing key for distribution.

## Install and configure

1. With the existing Wi-Fi ADB connection active, run `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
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
