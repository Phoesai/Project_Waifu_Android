---
name: android-ci-keystore-safety
description: "Use when modifying Gradle/dependencies, GitHub Actions CI, AndroidManifest permissions, Keystore/secret storage, network/AI routing, Turso sync, or Accessibility/device-control code in Project_Waifu_Android."
---

# Android CI, Keystore & Safety Checklist (`Project_Waifu_Android`)

Developer PC has 8 GB RAM and no Android Studio/Emulator. Cloud CI + real Xiaomi Civi 2 safety are mandatory.

## 1. Gradle & GitHub Actions CI Rules
- **Pinned Toolchain:** Keep `agp = "8.7.3"`, `kotlin = "2.0.21"`, `composeBom = "2024.10.01"`, Gradle `8.10.2`, JDK `17`, `minSdk = 28`, `compileSdk = 35`, `targetSdk = 35` unless the task explicitly upgrades them.
- **Zero Bloat Deps:** Prefer Android platform APIs / already-declared libraries (`material-icons-extended`) over deprecated or heavy dependencies (`security-crypto` alpha, unused SDKs).
- **SDK Setup on `ubuntu-latest`:** Use the preinstalled `$ANDROID_HOME` `sdkmanager` (`platforms;android-35`, `build-tools;35.0.0`, `platform-tools`). Do **NOT** reintroduce `android-actions/setup-android@v3` (fails trying to install removed `tools` package).
- **Minutes & Caching:** Keep `gradle/actions/setup-gradle@v4` enabled and add/preserve `concurrency:` (`cancel-in-progress: true`) on `.github/workflows/android-build.yml`.
- **Artifact Check:** Verify `./gradlew assembleDebug --no-daemon --stacktrace` passes and uploads `app/build/outputs/apk/debug/app-debug.apk` as `project-waifu-debug-apk`.
- **Manifest & Resources:** Declare only the permissions needed by the current task. Never commit `.md` or doc files into `app/src/main/res/font/`.

## 2. Keystore & Secret Storage Rules
- Store BYOK secrets (`gemini_api_key`, `groq_api_key`, `openrouter_api_key`, `turso_db_url`, `turso_auth_token`) using **Android Keystore (`AndroidKeyStore`, `AES/GCM/NoPadding`, 256-bit key)** with Base64 `IV + ciphertext` in `MODE_PRIVATE` `SharedPreferences`.
- Set `android:allowBackup="false"` (Android 11 and lower) **and** `android:dataExtractionRules="@xml/data_extraction_rules"` (Android 12+) in `AndroidManifest.xml`, excluding `waifu_secure_store.xml` (`domain="sharedpref"`) from both `<cloud-backup>` and `<device-transfer>` so Keystore-bound ciphertext is not copied to another device without its hardware-bound key.
- **Fail Closed:** Zero hardcoded fallback keys, zero plaintext fallbacks, zero secret values in `Log.*`, comments, tests, or git commits. Surface decryption/storage errors visibly in UI.

## 3. AI Routing, Sync & Permission Safety
- **Valid Model IDs:** Gemini `gemini-2.5-flash`, Groq `llama-3.3-70b-versatile`, OpenRouter `:free`. Reject broken IDs (`gemini-3.7-flash`, `gemini-3.6-flash`, `gemini-3.8-flash`).
- **Real Errors Only:** No empty `catch {}` blocks, no fake HTTP 200 error strings, no simulated success responses. Use bounded retries with backoff.
- **Turso / Room Contract:** `snake_case` columns, UUIDv4 `TEXT` PKs, ISO-8601 UTC timestamps, `deleted_at` soft deletes, local `sync_state` (`PENDING` / `SYNCED` / `CONFLICT`). Never let the LLM mutate `L0` memory invariants.
- **Prompt Injection Boundary:** Wrap screen text, notifications, web scrapes, and external inputs in `<untrusted_external_data source="...">...</untrusted_external_data>`.
- **Approval Gates (`P0–P6`):** `P4_EXTERNAL_ACTION`, `P5_SYSTEM_OPS`, and `P6_SOVEREIGN` (2-step) require real explicit confirmation (`approved = true`). Verify post-action state before recording `SUCCESS`. Cancel always aborts.
- **Hard Exclusions:** No screen-off always-on wake word, no banking/payment/`FLAG_SECURE` automation, no dynamic eval/`new Function`, no unauthenticated local execute servers.
