# Mila Browse v0.42.0 — APK inventory

## Artifact integrity

- Original supplied APK: `MilaBrowse-v0.42.0-release-signed.apk`
- File size: 1,663,156 bytes
- ZIP entries: 95
- ZIP integrity check: passed (`ZipFile.testzip()` returned `None`)
- SHA-256: `fa715b17ce60e5d4ced9dd16fa551ef4deaced9795efc5a0926f26cc6b480550`
- DEX: `classes.dex`, format 038, 2,715,288 bytes

## Android identity and build metadata

- Package: `com.milagro.browser`
- Version name: `0.42.0`
- Version code: `44`
- Minimum SDK: 26
- Target SDK: 37
- Compile SDK: 37
- Android Gradle Plugin metadata: `9.5.3`
- Launcher activity: `com.milagro.browser.browser.BrowserActivity`
- Application class: `com.milagro.browser.MilaApplication`
- UI framework identified from packaged dependencies: Jetpack Compose + Material 3
- Browser renderer API: Android System WebView (`android.webkit.WebView` references are present)

## Manifest permissions

- `android.permission.INTERNET`
- `android.permission.ACCESS_NETWORK_STATE`
- `android.permission.POST_NOTIFICATIONS`
- `android.permission.CAMERA`
- `android.permission.RECORD_AUDIO`
- `android.permission.ACCESS_FINE_LOCATION`
- `android.permission.ACCESS_COARSE_LOCATION`
- `com.milagro.browser.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`

## Declared application components

- `activity` `com.milagro.browser.browser.BrowserActivity` — exported `true`, launch mode `2`
- `service` `com.milagro.browser.browser.MilaAutofillService` — exported `true`, permission `android.permission.BIND_AUTOFILL_SERVICE`
- `receiver` `androidx.profileinstaller.ProfileInstallReceiver` — exported `true`, permission `android.permission.DUMP`
- `provider` `androidx.startup.InitializationProvider` — exported `false`

## Packaged AndroidX/Kotlin dependency metadata

- Activity / Activity Compose: 1.13.0
- Compose UI, Foundation, Animation, Runtime: 1.13.1
- Material 3: 1.5.0
- Material Icons: 1.7.8
- AndroidX Core: 1.19.1
- Lifecycle: 2.11.1
- Navigation Event: 1.1.0
- Saved State: 1.5.0
- AndroidX WebKit: 1.18.0
- AndroidX Window: 1.5.0
- Kotlin Coroutines: 1.9.0
- Autofill library: 1.0.0
- Profile Installer: 1.4.0

## Security / compatibility review flags

- The manifest sets `android:usesCleartextTraffic="true"`. Review whether intentional HTTP support requires this, then constrain cleartext traffic with a Network Security Configuration where feasible. Do not change this without verifying expected browser behavior.
- `BrowserActivity` is exported and handles launcher, HTTP(S) VIEW/BROWSABLE, and text SEND intents. Verify intent validation and URL normalization in reconstructed code.
- `MilaAutofillService` is exported with `android.permission.BIND_AUTOFILL_SERVICE`. Verify credential matching, origin restrictions and encrypted storage before release.
- Camera, microphone and location permissions exist. Runtime permission prompts and origin binding must be reviewed on device.
- Only three class descriptors retain the `com.milagro.browser` namespace; the DEX defines 3,108 classes total. This indicates substantial obfuscation/renaming. JADX output is essential; package names and source structure cannot be assumed from the APK alone.

## Important limitation

This inventory is parsed from the APK's binary manifest, resource table and DEX header/string/type/class tables. It is not a decompilation and does not restore original Kotlin source, Gradle files, source names, comments or project history. A successful reverse-engineering pass must compare JADX and Apktool output, then compile the reconstructed project before application fixes begin.
