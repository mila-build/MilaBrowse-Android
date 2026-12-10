# Launcher and splash icon recovery

The baseline includes an adaptive launcher icon and separate light/dark splash windows. The icon is implemented as Android VectorDrawable resources; it is not a raster image.

## Resource mapping

| Resource name | Packaged entry | Purpose |
|---|---|---|
| `mila_launcher_background` | color resource | White launcher-icon background (`#FFFFFFFF`) |
| `mila_launcher_foreground` | `res/6-.xml` | 108dp foreground mark |
| `mila_launcher_monochrome` | `res/R-.xml` | White monochrome adaptive-icon mark |
| `mila_splash_icon` | `res/YP.xml` | 144dp splash mark |
| `mila_splash_window` | `res/KP.xml` | Light splash background plus centered icon |
| `mila_splash_window_dark` | `res/Or.xml` | Dark splash background plus centered icon |

The adaptive icon in `res/BW.xml` points to the white background, launcher foreground and monochrome layer.

## Original mark geometry

- Launcher viewport: 108 × 108.
- Splash viewport: 144 × 144, with an 18dp inset translation.
- The mark is a circular G-like ring with a short horizontal stroke extending inward from the right.
- Launcher ring stroke: 7.5 units; splash ring stroke: 12 units.
- The circular stroke uses a sweep gradient with stops: `#EA4335`, `#F6A94A`, `#FBBC05`, `#79C66B`, `#34A853`, `#35A7B9`, `#4285F4`, `#7C75D8`, returning to `#EA4335`.
- The horizontal segment uses a linear red-to-blue gradient: `#EA4335` → `#8AB4F8` → `#4285F4`.
- The monochrome resource renders the same path in white.

## Reconstruction guidance

Preserve these recovered vector paths and gradient stops as the baseline logo. Do not replace them with a text glyph, an approximate M, or a raster redraw. Keep wallpaper handling separate: the user's earlier request to avoid vector wallpaper assets does not apply to the launcher/splash logo.

The APK's compiled resource IDs are references only; resolve them to resource names when recreating XML in the Android project.
