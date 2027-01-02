# PhoneLink — technical verification note (2027-01-02)

## Repository state checked
- Default branch: `main`
- Main HEAD: `848a14128fcb1f74857a6a8fd0b2cfc6a7765f7e`
- Latest successful workflow inspected: run `52953449297`, run number `141`, event `push`, head SHA `848a14128fcb1f74857a6a8fd0b2cfc6a7765f7e`, completed 2026-12-31 11:08:35 UTC.
- The workflow job steps report successful script validation, mocked ADB collector test, offline report analyzer test, Gradle unit tests, debug APK build, and source packaging.
- Two non-expired artifacts were listed for that run: `phonelink-m393-diagnostic-apk` (32,813 bytes; artifact SHA-256 digest `eecda9e79113f37d16269dfc08866d45edbf6bf31e2673e0640da7da89ccb06`) and `phonelink-m393-source` (102,159 bytes; digest `daf3c0dcfdf3d3422db813211d5a6e71eb127dd1124d592a34ffbcd12e0ed22c`). These digests are for the uploaded artifact ZIPs, not necessarily the APK file inside the ZIP.
- The only open PR observed was #17, still open, from `docs/android13-runtime-audit-2026-12-05`; Issue #18 remains open. No new workflow run was found after run #141 in the latest ten-run listing.
- Main source tree includes `HfpClientServiceDetector.java`, `BluetoothProfileState.java`, `BluetoothServiceUuid.java`, `AudioRouteDescription.java`, `BluetoothPermissionGate.java`, and unit tests. The current app remains a diagnostic utility, not a complete calling app.

## Android 13 HFP interpretation
- AOSP contains an HFP Client implementation (`HeadsetClientService`) and the Bluetooth adapter's profile configuration maps HFP Client to the product resource flag `profile_supported_hfpclient`. The presence of this code in AOSP does not prove that a specific M393 firmware enables the profile.
- Android 13's resource `hfp_client_connection_service_enabled=false` controls the HFP Client ConnectionService/Telecom integration. It must not be treated as proof that the HFP Client profile itself is disabled; these are separate gates.
- A third-party APK cannot assume privileged HFP Client control. `BLUETOOTH_CONNECT` and `BLUETOOTH_SCAN` are runtime permissions for ordinary Bluetooth operations; `BLUETOOTH_PRIVILEGED` is not available to ordinary third-party apps.
- `AudioManager.setCommunicationDevice()` selects a communication output device; it is not an API for bridging an HFP Client link to a separate HFP Audio Gateway link. Actual simultaneous link and SCO routing behavior depends on the Bluetooth stack, audio HAL, controller/firmware, and vendor policy.

## Evidence still missing
1. M393 runtime evidence: build fingerprint, Bluetooth stack/vendor implementation, actual adapter-reported HFP Client support and service state.
2. Phone evidence: the kosher phone's advertised HFP Audio Gateway role and successful HFP negotiation with M393.
3. Headset evidence: the separate headset's HFP Hands-Free role and successful HFP connection to M393.
4. Concurrent test: both links connected at once, call-control signaling, SCO audio path, microphone uplink and downlink, plus stability after reconnect/screen-off.
5. No claim is made here that Dual-HFP, call control, or audio bridging works on M393.

## Next validation sequence
1. Run the existing privacy-minimized ADB collector on the physical M393 and save its report.
2. Inspect adapter features/profile state and Bluetooth service dumps; distinguish service-name matches from adapter-reported support and live connection state.
3. Pair/test the phone alone, then headset alone, then test both together. Record profile state and call audio routing for each stage.
4. Only after device evidence, decide whether a privileged/system-image change is necessary. Do not attempt to bypass Android permission boundaries from a normal APK.

## Sources
- AOSP Android 13 Bluetooth profile configuration: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/android13-release/android/app/res/values/config.xml
- AOSP Bluetooth profile wiring / HFP Client implementation: https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/android13-release/android/app/src/com/android/bluetooth/hfpclient/HeadsetClientService.java
- Android Bluetooth permissions: https://developer.android.com/develop/connectivity/bluetooth/bt-permissions
- Android Bluetooth permission reference: https://developer.android.com/reference/android/Manifest.permission
- Android AudioManager: https://developer.android.com/reference/android/media/AudioManager

---
This note records public source/repository evidence only. It does not report a physical M393 test or new APK build.
