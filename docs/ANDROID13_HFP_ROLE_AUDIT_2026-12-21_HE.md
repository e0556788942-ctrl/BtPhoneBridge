# PhoneLink — Android 13 HFP role audit (2026-12-21)

## Purpose

This note separates three questions that must not be conflated:

1. Does the Android build contain an HFP Client service component?
2. Can an ordinary third-party APK control that service?
3. Can the device maintain HFP Client to a phone and HFP Audio Gateway to a headset at the same time?

A positive answer to one does not prove the next.

## Evidence from the current PhoneLink source branch

Audited branch: `docs/android13-runtime-audit-2026-12-05`  
Audited commit: `e8711294d11dd67d0476bd10df4b069fb7561f6c`

- The app targets API 33 and has `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `RECORD_AUDIO`, and `MODIFY_AUDIO_SETTINGS` in its manifest.
- `HfpClientServiceDetector` is a name-only matcher for strings containing `hfpclient` or `headsetclient`. It is not a runtime connection test and cannot establish that the service is enabled, bound, or operational.
- The current app is a diagnostic app. Its public `BluetoothHeadset` observation concerns the local Headset profile service and must not be presented as proof of the separate HFP Client role toward the phone.

## Android 13 platform findings

The AOSP Android 13 Bluetooth manifest includes a service component named `com.android.bluetooth.hfpclient.HeadsetClientService` and an HFP Client `ConnectionService`. This proves that the AOSP source tree contains an implementation component; it does not prove that a vendor M393 build enables it or exposes it to third-party applications.

The public Android `BluetoothHeadset` API documents support for one connected Bluetooth Headset at a time. That limit applies to this public Headset profile API. It does **not**, by itself, settle whether a separate HFP Client service can operate concurrently. Dual-role concurrency must be tested on the actual vendor build.

For Android 13 communication routing, use `AudioManager.getAvailableCommunicationDevices()` and `setCommunicationDevice()` for the app's communication route. The selected item is an output/sink; Android selects the matching input/source. This API selects a route for the app. It does not bridge two independent Bluetooth HFP call legs and does not create an HFP Client.

## What is and is not established

| Question | Current conclusion |
|---|---|
| AOSP source contains HFP Client service code | Yes |
| M393 vendor image enables that service | Unknown; requires runtime evidence |
| Ordinary APK can manage full HFP Client calls | Not established; hidden/System API and privileged permission barriers apply |
| Public BluetoothHeadset supports one connected headset | Documented |
| That public limit alone proves Dual-HFP impossible | No |
| setCommunicationDevice bridges phone HFP to headset HFP | No; it is route selection, not a call-audio bridge |
| M393 + kosher phone + separate headset tested end-to-end | No |

## Required device evidence

On the actual M393 Android 13 build, collect a diagnostic report containing:

- Build fingerprint and Bluetooth package/component state.
- Whether `com.android.bluetooth.hfpclient.HeadsetClientService` is present and enabled (if the vendor uses AOSP package naming).
- Bluetooth profile connection-state events for the phone and headset separately.
- Available communication-device list before and after headset connection.
- Active communication device while a controlled test call is in progress.
- Confirmation that both microphone uplink and speaker downlink are routed as intended.

Do not infer HFP Client support from SDP UUID alone. SDP describes remote services; it does not prove that the local M393 stack can act as the required HFP Client.

## Acceptance sequence

1. Verify the kosher phone advertises HFP Audio Gateway (AG) and can pair with a known HFP Hands-Free client.
2. Verify the M393 exposes a functioning HFP Client role and establishes the HFP service-level connection to that phone.
3. Separately verify M393 as HFP Audio Gateway with one headset.
4. Test simultaneous operation with both peers connected.
5. During a controlled call, verify bidirectional voice and correct microphone/speaker routing.
6. Only after steps 1–5 pass should call-control UI work be treated as an end-to-end implementation target.

## References

- Android BluetoothHeadset API: https://developer.android.com/reference/android/bluetooth/BluetoothHeadset
- Android AudioManager API: https://developer.android.com/reference/android/media/AudioManager
- Android 13 AOSP Bluetooth manifest: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/android13-mainline-mediaprovider-release/android/app/src/AndroidManifest.xml
- Android 13 AOSP HFP Client service: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/android13-release/android/app/src/com/android/bluetooth/hfpclient/HeadsetClientService.java

## Status

Documentation audit only. No M393 hardware test was run, no HFP call was established, and no APK was built in this audit.
