# APK-derived patch overlay

This project is being maintained from the signed v0.42.0 APK because the original Android Studio/Kotlin source project is unavailable.

The baseline APK is immutable. The CI pipeline decodes it with Apktool 3.0.3, applies these overlays, and rebuilds an unsigned APK from smali and resources.

## Overlay layout

Add only files that you actually change:

- `smali/` — replacement or new Smali files, preserving the path relative to Apktool's `smali/` root.
- `res/` — Android resource overrides, preserving the path relative to Apktool's `res/` root.
- `assets/` — asset overrides, preserving the path relative to Apktool's `assets/` root.
- `AndroidManifest.xml` — complete replacement decoded manifest, only when a manifest change is necessary.

Example:

```
patches/
  smali/
    com/milagro/browser/browser/BrowserActivity.smali
  res/
    values/strings.xml
```

Do not copy the entire decoded tree into Git. Keep the overlay minimal and reviewable.

## Required process for every change

1. Decode the unchanged baseline APK.
2. Apply overlays to the decoded tree.
3. Rebuild with Apktool.
4. Verify output ZIP integrity, package identity and version metadata.
5. Sign only through a separately controlled signing process; never commit a private keystore or password.
6. Run the relevant regression tests and Android device checks before calling the feature fixed.

## Current limitation

JADX can recover readable Java-like code, but most app implementation classes have been obfuscated and 14 classes produce invalid Java placeholders. The original bytecode can be rebuilt through Apktool; code edits should be made in reviewed smali/resource overlays until a maintainable source project is reconstructed.

## Priority areas for the first patch series

1. Private-mode exit and cleanup.
2. Navigation/back dispatcher and black transition/overlay behavior.
3. Tab open/close behavior and two-column preview grid.
4. Profile routing and profile settings separation.
5. Address/search placement and keyboard focus timing.
6. Shared dialogs, site-info sheet, browser tools and customization menus.
7. User-script management and profile-scoped persistence.

Each patch must include a clear description of the behavior change and an appropriate regression check.
