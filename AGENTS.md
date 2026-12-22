# AGENTS.md — Project Waifu Android Rules

## Project Goal
Build a native Android AI Assistant (`Project_Waifu_Android`, package `com.phoesai.waifuagent`) in Kotlin + Jetpack Compose targeting **Xiaomi Civi 2 (8 GB / 256 GB, Android 12–15/HyperOS)** with practical **Apple Siri-level utility**: voice/text chat, Burmese & English support, reminders/alarms/timers, app launching, notes/tasks, persistent cross-device memory, and approval-gated screen assistance.

Read `docs/UNIFIED_WAIFU_SPEC.md` before designing or implementing any feature.

## Repo Skills (`.agents/skills/`)
Load only the skill(s) relevant to the current task to save context tokens:

| Skill | Path | Read when |
|---|---|---|
| **Compose Cyberpunk UI** | `.agents/skills/compose-cyberpunk-ui/SKILL.md` | Building or polishing Compose UI, persona themes, `AICoreHUD`, glass cards, Myanmar text, or safe-area layouts |
| **Android CI & Keystore Safety** | `.agents/skills/android-ci-keystore-safety/SKILL.md` | Touching Gradle/CI workflows, `AndroidManifest.xml`, Keystore/secrets, AI routing, Turso/Room schema, or permission/approval gates |
| **Waifu Concise Workflow** | `.agents/skills/waifu-concise-workflow/SKILL.md` | Every coding task (branch/PR discipline, scoped edits, honest CI check, terse report) |

*(If your agent runtime does not auto-discover `.agents/skills/`, open the matching `SKILL.md` manually before editing.)*

## Build & Workflow Constraints
- **Cloud Build Only:** The developer's PC has 8 GB RAM and NO Android Studio/Emulator. Every change must build cleanly via **GitHub Actions** (`./gradlew assembleDebug`).
- Keep Gradle memory/caching sensible in `.github/workflows/android-build.yml` and upload the debug APK as a workflow artifact.
- Work **step-by-step**: change only the files required for the requested task. Never rewrite unrelated modules or add unrequested features.
- Before claiming a task is done, list modified files and ensure compilation/tests pass in CI (or clearly flag anything not executed).

## Architecture & Tech Stack
- **UI:** Kotlin + Jetpack Compose + Material 3, dark cyberpunk glass HUD, 5 bottom tabs, dynamic persona theme (`alice`, `zero_two`, `mikasa`). Bundle `Noto Sans Myanmar` (standard Myanmar Unicode only; never Zawgyi).
- **AI Routing (BYOK):** No hardcoded secrets. Store API keys in Android Keystore / `EncryptedSharedPreferences`.
  - Primary free cloud routing: Gemini (`gemini-2.5-flash`), Groq (`llama-3.3-70b-versatile` text / vision model when configured), OpenRouter (`:free` fallback).
  - Never use broken model IDs like `gemini-3.7-flash`, `gemini-3.6-flash`, or `gemini-3.8-flash`.
- **Memory & Sync:** Local Room (SQLite) is the primary offline-first source of truth. Cloud sync targets **Turso (`libSQL`)** over HTTPS using `snake_case` columns, UUIDv4 primary keys, ISO-8601 UTC timestamps, and `deleted_at` soft deletes.
- **Device Control Progression:**
  - MVP: `AccessibilityService` + `ForegroundService` + Floating HUD Orb + Default Digital Assistant intent (`VOICE_ASSIST`).
  - Later upgrade: Hidden `VirtualDisplay` + Wireless Debugging (ADB/Shizuku), inspired by `wangzan101/Mika` (Apache-2.0) and `larrywg/freedive` (MIT).

## Strict Safety & Quality Rules
1. **No fake / simulated successes.** If an API key is missing, a permission is denied, or a network call fails, surface the real error clearly.
2. **Enforce real approval gates.** Actions at `P4+` (send message/email, delete data, modify settings, destructive ops) require an explicit user confirmation overlay with real `approved = true` verification — Cancel must ALWAYS abort, never execute.
3. **Prompt injection boundary.** Wrap all screen text, notifications, web scrapes, and external content inside `<untrusted_external_data source="...">...</untrusted_external_data>` before passing to any LLM.
4. **Hard exclusions (do NOT build):**
   - No always-on background wake-word listening ("Hey Alice") while screen is off.
   - No automated clicks/reads inside banking, payment, or `FLAG_SECURE` apps (maintain a user-editable blocklist).
   - No embedded Linux sandbox, heavy 3D avatars, or fragile 15+ step autonomous loops.
   - No `new Function`/dynamic eval, no unauthenticated local execute servers, no hardcoded encryption fallback keys.
5. **Small, verified edits:** Prefer explicit state machines, sealed classes, bounded retries with backoff, and proper error logging (never empty `catch {}` blocks).
