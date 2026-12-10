# Mila Browse v0.42.0 — recovery findings

## Recovery result

The signed baseline APK was uploaded to the private repository and verified in GitHub Actions.

- Workflow run: [APK reconstruction analysis #3](https://github.com/mila-build/MilaBrowse-Android/actions/runs/48581830266)
- Workflow result: success
- Artifact: `MilaBrowse-v0.42.0-decompilation` (9,067,833 bytes; expires December 24, 2026)
- Original APK bytes: 1,663,156
- APK SHA-256: `fa715b17ce60e5d4ced9dd16fa551ef4deaced9795efc5a0926f26cc6b480550`
- APK certificate SHA-256: `b68079e1eb3eb96d9b7f63f1e2b7a77a0f698ce9a7e26a305a4e300614548515`
- Signature schemes: APK Signature Scheme v2 and v3 verified
- Apktool 3.0.3: decoded manifest, resources and smali successfully
- JADX 1.5.7: emitted 2,904 Java-like source files; returned exit code 3 after 82 decompilation errors. Partial output, complete log and status report were preserved.

## Application facts recovered

- Package: `com.milagro.browser`
- Version: `0.42.0` (version code 44)
- Minimum SDK: 26
- Target SDK: 37
- Compile SDK: 37
- Launcher: `com.milagro.browser.browser.BrowserActivity`
- Application: `com.milagro.browser.MilaApplication`
- Android Autofill service: `com.milagro.browser.browser.MilaAutofillService`
- UI stack: Jetpack Compose / Material 3
- Browser engine: Android System WebView
- Multi-profile browser profiles are present in application startup and activity state.
- The primary Activity has a 3,807-line decompiled Java-like file and includes WebView navigation, permission, download, lifecycle, profile and private-session logic.

## Obfuscation and source recovery limits

The DEX contains 3,108 class definitions. Only the main application entry points retain the original application package names. Most app implementation classes are under the generic `defpackage` namespace and carry short identifiers. This is consistent with aggressive R8/ProGuard obfuscation.

JADX emitted 2,904 Java-like source files across the app and embedded AndroidX/platform/support code. The 82 JADX errors mean some classes are incomplete or unavailable. The resulting Java is not the original Kotlin source:
- original Kotlin names, comments and source layout are not restored;
- Compose compiler-generated classes may not become clean, directly compilable Java;
- original Gradle build scripts and exact source dependencies are absent;
- decompiled code requires review and reconstruction before it is a maintainable Android Studio project.

The GitHub Actions artifact is a forensic/reconstruction input, not a finished Android source project or APK release.

## Signing compatibility

The APK is signed with one RSA 3072-bit signer. Certificate subject:

`CN=Mila Browse, O=Mila Browse, C=NG`

Certificate SHA-256:

`b68079e1eb3eb96d9b7f63f1e2b7a77a0f698ce9a7e26a305a4e300614548515`

The APK contains only the public signing certificate, not the private signing key. An update APK cannot be assumed install-compatible with the installed v0.42.0 app unless the matching private key is recovered or the app is reinstalled after uninstalling the old signature. Do not upload release keystores or passwords into this repository.

## Security review flags from the manifest

- `android:usesCleartextTraffic="true"` is enabled. Review whether HTTP support is intentional and constrain cleartext hosts where possible; do not change it blindly.
- `BrowserActivity` is exported and receives HTTP(S) VIEW/BROWSABLE intents and text SEND intents. Reconstructed intent handling must validate and normalize external URLs.
- Camera, microphone and location permissions are declared. Validate Android runtime permission handling and website-origin restrictions.
- The exported autofill service is protected by `android.permission.BIND_AUTOFILL_SERVICE`; review origin-bound matching and encrypted data storage.

## Original brand assets

The launcher and splash resources were recovered as vectors. Preserve the existing G-like multi-colour ring, its gradients, white launcher background and monochrome variant. Do not approximate it with a font glyph or raster asset.

See [ICON_RECOVERY.md](ICON_RECOVERY.md).

## Next reconstruction sequence

1. Map the obfuscated `defpackage` classes called from BrowserActivity and the app-specific persistence models.
2. Identify Compose root/content lambdas and map them to screen responsibilities.
3. Reconstruct a minimal Gradle project and compile it before porting features.
4. Implement navigation, tab/private-mode state, profile isolation, storage, permissions and downloads in testable modules.
5. Port visual resources and shared UI components from decoded resources and recovered behavior.
6. Run unit tests, lint, instrumentation and real-device checks.
7. Release only after matching-signature strategy and the required device acceptance tests are resolved.

**Current state:** APK upload, checksum verification, package/signature inspection, Apktool decode and partial JADX decompilation succeeded. An experimental Android Studio/Gradle project layout has been generated in CI; source compilation is still unconfirmed and no new APK has been released.
## Experimental Android project build — December 10, 2026

A separate CI workflow now attempts to turn the decompiled files into an Android project.

- Run: [Reconstruct Android project from APK](https://github.com/mila-build/MilaBrowse-Android/actions/runs/48583637797)
- The runner uses JDK 17, AGP 9.5.3, Gradle 9.6.0, SDK API 37.0 and Android Build Tools 36.0.0.
- Compatibility workaround: GitHub's runner exposes the API 37 platform as `android-37.0`; the workflow creates the `android-37` path alias expected by AGP.
- The previous setup-only failures (API 37 package naming and Gradle checksum parsing) have been corrected.
- Current run has completed SDK provisioning, artifact retrieval, project/resource/native library layout, and Gradle installation.
- At the time of this report, `:app:compileDebugJavaWithJavac` is still running. No compile pass or APK assembly is yet confirmed.

The experimental project is retained as a CI artifact. It is not yet committed as the maintained source tree because its Java-like files are decompiled, obfuscated and may need substantial repairs. A debug build, if produced, must still be installed and tested on a device; a debug APK is not a release APK.

