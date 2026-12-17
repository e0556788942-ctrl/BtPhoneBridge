# PhoneLink M393 — Android 13 runtime evidence checklist

Updated: 2026-12-05

This checklist is deliberately read-only. It collects evidence from the actual M393 without changing Bluetooth settings, pairing devices, rooting the player, or assuming that a property/API is available.

## Why this check is separate from the APK report

The PhoneLink APK can observe public Android APIs such as paired devices, public HEADSET/A2DP profile state, and communication audio devices. A normal third-party APK cannot treat hidden/system HFP Client APIs as available merely because the Bluetooth system package contains a class with a matching name.

Android documents `BLUETOOTH_CONNECT` and `BLUETOOTH_SCAN` as runtime permissions for Android 12+; `BLUETOOTH_PRIVILEGED` is explicitly not for third-party apps. See:
- https://developer.android.com/reference/android/Manifest.permission
- https://developer.android.com/reference/android/bluetooth/BluetoothHeadset
- https://developer.android.com/reference/android/media/AudioManager

AOSP's HFP role properties are vendor-configured and read at Bluetooth initialization:
- `bluetooth.profile.hfp.hf.enabled` — local Hands-Free role (needed by M393 toward the phone)
- `bluetooth.profile.hfp.ag.enabled` — local Audio Gateway role (needed by M393 toward the headset)
- `bluetooth.hfp.software_datapath.enabled` — datapath configuration; not proof of a working call path

Reference:
https://android.googlesource.com/platform/system/libsysprop/+/refs/heads/android13-release/srcs/android/sysprop/BluetoothProperties.sysprop

## Collect a privacy-minimized device snapshot

Connect the M393 by USB, enable USB debugging through its normal settings, and authorize the computer on the player. From a terminal with Android Platform Tools:

```sh
adb devices
adb shell getprop ro.product.model
adb shell getprop ro.build.version.release
adb shell getprop ro.build.version.sdk
adb shell getprop ro.build.fingerprint
adb shell getprop bluetooth.profile.hfp.hf.enabled
adb shell getprop bluetooth.profile.hfp.ag.enabled
adb shell getprop bluetooth.hfp.software_datapath.enabled
adb shell dumpsys bluetooth_manager
adb shell dumpsys package com.android.bluetooth
adb shell dumpsys audio
```

Some vendors use a Bluetooth package other than `com.android.bluetooth`. If that package is absent, do not infer that Bluetooth is absent; record the package-not-found result and use the package name shown by the system's Bluetooth settings / package inventory.

Property output can be blank or access-restricted. Record blank as **NOT EXPOSED**, not false. A true property is only evidence of configured role; it does not prove that the profile service started, a peer connected, or both roles can operate simultaneously.

## Minimal evidence table

Do not share MAC addresses, phone numbers, contact names, or call contents. Redact paired-device names if they identify a person.

```text
M393 model:
Android release / SDK:
Build fingerprint (redact serial-like suffix if present):
HFP HF property: true / false / not exposed
HFP AG property: true / false / not exposed
HFP software datapath property: true / false / not exposed
Bluetooth manager: running / stopped / error / unclear
Bluetooth package: package name / not found / unclear
Headset profile state from PhoneLink: connected / disconnected / unavailable
A2DP profile state from PhoneLink: connected / disconnected / unavailable
Communication output device types: (no names or addresses)
Communication input device types: (no names or addresses)
Notes:
```

## Interpretation gates

1. **Configured role**: read the vendor properties. This is not a runtime connection test.
2. **Service present/enabled**: inspect the Bluetooth package dump. Component presence is not proof that the service is bound or usable.
3. **Peer advertises role**: use PhoneLink's per-device SDP result. HFP AG UUID is `0x111F`; HFP HF UUID is `0x111E`. HSP UUIDs must remain separate.
4. **Actual link**: require an observed connection state for the specific profile and peer. A public local `BluetoothHeadset` state describes M393 as Audio Gateway toward a headset; it does not report M393's HFP Client link to the phone.
5. **Dual-HFP**: only PASS if the M393's HF-to-phone and AG-to-headset links are both observed connected at the same time, then survive a controlled reconnect.
6. **Call audio**: only PASS after an ordinary, consented test call proves both downlink (phone to headset) and uplink (headset microphone to phone). App-generated AudioTrack/AudioRecord tests are not call-path evidence.

## Audio routing limitation

Android 13's `AudioManager.setCommunicationDevice()` selects an output communication device for the calling app and automatically selects a matching input. It does not bridge two independent HFP links or take ownership of the cellular call audio path.

Android 13 guidance:
https://developer.android.com/develop/connectivity/bluetooth/ble-audio/audio-manager

AOSP audio architecture also documents that SCO call audio depends on integration among Bluetooth, Telecom, Audio Policy, and the vendor Audio HAL:
https://source.android.com/docs/core/audio/sco-audio-mgmt

## Decision

- If HFP HF is false/not exposed and no vendor HFP Client service is available, stop app-only HFP Client implementation; obtain a vendor firmware/system integration path first.
- If HF and AG are configured but only one link remains active, investigate controller/stack concurrency and vendor Audio HAL before writing call UI.
- If both links stay active but either call direction fails, treat it as an audio policy/HAL datapath issue, not a UI issue.
- Do not label the device compatible until the dual-link and two-way call gates pass on the physical M393.

## Public API concurrency boundary (important)

Android's public `BluetoothHeadset` reference explicitly says that Android supports one connected Bluetooth Headset at a time for this profile API. This is a concrete limit for the local public HEADSET/HFP Audio-Gateway side exposed through `BluetoothHeadset`; it must not be misread as proof that the separate system HFP Client role can never coexist. Conversely, the existence of an HFP Client service does not override or prove concurrency. The only acceptable Dual-HFP result remains a simultaneous physical test of the HF-to-phone link and AG-to-headset link on this exact firmware.

Reference: https://developer.android.com/reference/android/bluetooth/BluetoothHeadset.html

Android 13's `AudioManager.setCommunicationDevice()` is documented for self-managed communication applications. It selects one output communication device and the matching input; it is not a public API for routing the cellular Telecom call stream between two independent Bluetooth peers. A normal app's successful call to this API therefore cannot be used as evidence that PhoneLink can bridge a cellular call.

Reference: https://developer.android.com/reference/android/media/AudioManager#setCommunicationDevice(android.media.AudioDeviceInfo)
