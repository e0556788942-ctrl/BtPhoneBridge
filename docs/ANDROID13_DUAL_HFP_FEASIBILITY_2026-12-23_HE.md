# PhoneLink — Android 13 Dual-HFP feasibility audit (2026-12-23)

## Scope
This is a public-source architecture review. No M393 device, kosher phone, or headset was connected during this review. It does not establish hardware compatibility and does not implement call control.

## Verified platform facts

1. **HFP Headset API is the local Audio-Gateway-side public API.** Android's `BluetoothHeadset` reference explicitly says Android supports one connected Bluetooth Headset at a time. This is a limit of that public profile API; it does not, by itself, prove that an independent HFP Client profile cannot coexist.
   Source: https://developer.android.com/reference/android/bluetooth/BluetoothHeadset

2. **An HFP Client implementation exists in AOSP source.** The current AOSP Bluetooth module contains `com.android.bluetooth.hfpclient.HeadsetClientService`, described as providing the Bluetooth Headset Client (HF Role). Presence in AOSP source is not proof that a particular Android 13 product image includes, enables, exposes, or permits a third-party app to control it.
   Source: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/android13-release/android/app/src/com/android/bluetooth/hfpclient/HeadsetClientService.java

3. **Public communication routing selects one communication output.** `AudioManager.setCommunicationDevice()` accepts a sink from `getAvailableCommunicationDevices()`; Android automatically selects the matching source. It does not provide a public API for bridging two independent HFP call legs or mixing/forwarding one call's microphone and speaker streams to another Bluetooth link.
   Source: https://developer.android.com/reference/android/media/AudioManager#setCommunicationDevice(android.media.AudioDeviceInfo)

4. **Android 13 migration guidance.** For communication apps, Android 13 (API 33) directs apps to `setCommunicationDevice()` instead of `startBluetoothSco()`; this remains backward-compatible with HFP headsets.
   Source: https://developer.android.com/develop/connectivity/bluetooth/ble-audio/audio-manager

5. **Combined audio routing is not an ordinary-app workaround.** AOSP describes selecting multiple preferred devices for a strategy as a capability for privileged apps using system APIs. This is distinct from a normal app choosing one communication device.
   Source: https://source.android.com/docs/core/audio/combined-audio-routing

## Feasibility conclusion

- A regular APK can perform permitted Bluetooth discovery and report public profile/device evidence subject to runtime permissions and OEM behavior.
- A regular APK cannot assume it can activate the platform HFP Client service, issue privileged HFP role operations, or bridge a cellular HFP session from the phone to a second HFP headset.
- The desired topology requires the M393 firmware to expose and enable both roles concurrently and a system-level audio/Telecom design that can route call control and bidirectional audio between them. A manufacturer/system-image change may be required.
- Even if both profiles appear connected, that alone does not prove simultaneous SCO/eSCO audio paths or correct microphone routing.

## Required device evidence (not yet collected)

From the M393:
- Exact build fingerprint, Android release, Bluetooth module version, chipset/controller and vendor stack.
- Whether the HFP Client service is present and enabled in the product image.
- Whether HFP Client and HFP Audio Gateway can both establish service-level connections concurrently.
- Available communication devices before and during each connection; selected communication device; audio device callbacks.
- A real two-way call test with the phone and a separate HFP headset, including uplink microphone and downlink audio.

From the phone:
- Model/firmware and whether it advertises HFP Audio Gateway (AG) and accepts an HFP Hands-Free (HF) connection.
- Whether its firmware permits the expected call-control commands and audio connection.

From the headset:
- HFP version and supported codecs (CVSD/mSBC where applicable), and confirmation of HFP rather than A2DP-only operation.

## Current project status
- Existing PhoneLink work is an evidence/discovery prototype, not a completed call bridge.
- GitHub Actions lookup for commit `e8711294d11dd67d0476bd10df4b069fb7561f6c` with event `push` returned no workflow runs in this check.
- No build, APK, M393 runtime capture, or physical call test was performed in this run.
- The open issue #18 remains the SDP evidence-integrity work item: https://github.com/e0556788942-ctrl/BtPhoneBridge/issues/18

## Next engineering gate
Do not implement UI call buttons as if they can originate cellular calls until the M393 confirms HFP Client availability and call-control access. First add a read-only runtime report for build fingerprint, package/service presence where accessible, Bluetooth profile states, and communication-device inventory. Then test one HFP link at a time, followed by concurrent profile establishment. Only after that should a system-level audio bridge be considered.
