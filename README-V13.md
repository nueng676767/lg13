# lg13 (13.0) — Liquid Glass Edition

## Changes
- Integrated `com.qmdeve.liquidglass:core:1.1.0` (MIT) as the Liquid Glass rendering engine.
- Added real refraction, chromatic dispersion, adjustable blur, tint and corner radius controls.
- Added a live Liquid Glass preview in the settings activity.
- Added a guarded LSPosed overlay integration for Dynamic Bar containers. If a target view cannot be sampled safely, the existing Android background-blur and Drawable styling remain as fallback.
- Reduced preview animation frequency and idle polling, and stopped invalidating the island continuously while idle.
- Fixed original-background restoration so repeated child-background stripping does not overwrite the saved original with `null`.
- Replaced repeated temporary Bitmap creation for album-art color sampling with direct pixel sampling.
- Updated CI to JDK 21 / AGP 9.5.0 / Gradle 9.6.0 / compileSdk 37 for the dependency's Java 21 requirement.

## Requirements
- Android 12+ for the module's native background blur path.
- Android 13+ for the full QmDeve Liquid Glass rendering path.
- JDK 21 for building.
- LSPosed enabled for `com.android.systemui` and/or `com.transsion.dynamicbar`.

## Build
The GitHub Actions workflow builds the debug APK on push or manual dispatch. Locally, with JDK 21 and Android SDK 35 installed:

```bash
gradle assembleDebug
```

The QmDeve library is resolved from Maven Central; it is declared as a dependency and is not vendored into this source archive. See `THIRD_PARTY_NOTICES.txt` for its MIT notice.

## Compatibility note
The overlay hook depends on the target Dynamic Bar hierarchy exposed by the device's XOS build. The settings preview uses the library's documented API directly. The system overlay path is guarded and falls back to the existing native blur / Drawable effect when a target container cannot be bound. It still requires on-device testing on the exact XOS version.

## 13.1 fix
- Stop stripping backgrounds from clickable / ripple / selector views (play-pause, next, prev, tap-to-collapse layers).
- Stop re-stripping every 1.5 s; strip only on attach and on size change.
- `put()` no longer re-applies an identical background (avoids relayout while the bar animates).

## 13.2 fix
- Root cause suspected: the module replaced the bar's backgrounds (LayerDrawable / null). The bar's own
  expand/collapse code can read or cast its backgrounds, so replacing them stalled collapse and button actions.
- Now the module never calls setBackground. Original drawables stay in place and only their alpha is changed
  (root = dark tint level, big inner layers = 0); the blur + glass are drawn in the view overlay; alphas are restored on detach.
- Removed the artwork scale/alpha animation (it overwrote the app's own artwork transform).
