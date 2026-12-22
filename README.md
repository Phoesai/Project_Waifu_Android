# Project Waifu — Android

Native Android AI assistant (`com.phoesai.waifuagent`) built in Kotlin + Jetpack
Compose, targeting the Xiaomi Civi 2 (Android 12–15 / HyperOS). See
`docs/UNIFIED_WAIFU_SPEC.md` and `AGENTS.md` for the full product/architecture
spec.

> **Branch:** `arena/031cf83d-project-waifu-android`
> **Task:** P1-1 — minimal clean native Android scaffold that compiles to a debug
> APK via GitHub Actions. No AI / Room / Turso / Voice / Orb / Accessibility
> logic is implemented yet.

## Tech stack (P1-1)

| Item | Value |
|---|---|
| Gradle | 8.10.2 (Kotlin DSL, version catalog) |
| Android Gradle Plugin | 8.7.3 |
| Kotlin | 2.0.21 (+ Compose compiler plugin) |
| Jetpack Compose BOM | 2024.10.01 |
| minSdk / targetSdk / compileSdk | 28 / 35 / 35 |
| UI | Compose + Material 3 + Material Icons Extended |
| Theme | Dark cyberpunk (bg `#050b14`, cyan `#06b6d4`) |

## Project layout

```
.
├── .github/workflows/android-build.yml   # CI: builds + uploads debug APK
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml           # INTERNET permission only (for now)
│       ├── java/com/phoesai/waifuagent/
│       │   ├── MainActivity.kt           # dark cyberpunk starter screen
│       │   └── ui/theme/Theme.kt         # Material 3 dark theme
│       └── res/                          # strings, colors, themes, launcher icon, font/ (reserved for Noto Sans Myanmar)
├── docs/fonts/README.md                  # placeholder: how to bundle Noto Sans Myanmar later (kept OUT of res/font/ — aapt2 rejects .md there)
├── build.gradle.kts                      # root build file (plugin aliases)
├── settings.gradle.kts
├── gradle/
│   ├── libs.versions.toml                # version catalog
│   └── wrapper/                         # gradlew + gradle-wrapper.jar (8.10.2)
├── gradle.properties
├── gradlew / gradlew.bat
└── AGENTS.md, docs/UNIFIED_WAIFU_SPEC.md
```

## Permissions (P1-1)

Only `android.permission.INTERNET` is declared — required so later tasks can call
cloud AI providers. Overlay (`SYSTEM_ALERT_WINDOW`), Accessibility
(`BIND_ACCESSIBILITY_SERVICE`), and Assistant (`VOICE_ASSIST`) permissions will be
added in their respective later tasks.

## How to download the APK from GitHub Actions

1. Push/merge to `main`, open a PR, or click **Actions → Android CI (Debug Build)
   → Run workflow** (manual `workflow_dispatch`).
2. Wait for the `build-debug-apk` job to finish (green check).
3. Open the finished workflow run and scroll to **Artifacts** on the right.
4. Click **`project-waifu-debug-apk`** to download `app-debug.apk`.
5. Install on a device (or side-load) — e.g. `adb install app-debug.apk`.

The artifact is produced by `actions/upload-artifact@v4` and expires per the
repo/organization retention policy (default 90 days).
