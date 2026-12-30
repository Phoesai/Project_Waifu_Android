# Project Waifu Android

A privacy-first, OLED-dark (`#05070D`) native Android AI assistant built with **Kotlin**, **Jetpack Compose**, **Room**, and a modular `:app` / `:core` architecture.

## Highlights

- **Unified Cyber OLED Design System:** Centralized `WaifuThemeTokens`, `WaifuGridBackdrop`, and `Modifier.liquidGlass` with persona-driven accents (Golden Integrity, Crimson Darling, Cyan Steel).
- **Mandatory Approval Gate:** Every tool action routes through `ProposalExecutor` and `ApprovalOverlay`—nothing runs without explicit owner confirmation.
- **Local-First Privacy & Security:**
  - `android:allowBackup="false"` with explicit `dataExtractionRules`.
  - Secrets (API keys, Turso credentials, Telegram bot token & owner ID) encrypted with Android Keystore AES-256-GCM via `SecretStore`.
  - Plain-language privacy disclosures on all AI call, recording, and demonstration features.
- **5-Tab Shell + Side Drawer + Overlay Routes:**
  - **Tabs (`AppTab`):** Chat, Assistant, Brain, Tools, Control.
  - **Drawer (`WaifuSideDrawer`):** Collapsible `More` section with long-press reorder and sticky chat search footer.
  - **Secondary Routes (`OverlayRoute`):** Searchable Settings Tree, Messaging Channels (Telegram pairing), Built-in Browser Start Page, Scheduled Task Composer, Multi-Filter Files Manager, AI Calls (Answer / Dial / Phone Settings), Teach Me Once flow, Brain Graph, Backup & Data, Advanced Diagnostics, and About.
- **Memory Graph & Voice:**
  - `BrainGraphScreen` wired to live Room database flows (`memories`, `knowledge`, `decisions`, `tasks`) via `BrainGraphMapper`.
  - Burmese/English speech-to-text (`SttManager`) and text-to-speech (`TtsManager`), plus floating orb HUD & Quick Settings tile integration.

## Project Structure

```text
Project_Waifu_Android/
├── app/
│   └── src/main/java/com/phoesai/waifuagent/
│       ├── MainActivity.kt
│       ├── data/           # ai, capture, channel, db, memory, proposals, reminders, safety, security, settings, sync, tools, voice
│       ├── service/        # FloatingOrbService, Quick Settings tile, accessibility & assist services
│       └── ui/
│           ├── components/ # WaifuSideDrawer, ApprovalOverlay, NewProjectDialog, TelegramPairingDialog, HUD & Markdown
│           ├── navigation/ # WaifuApp, AppTab, OverlayRoute, WaifuHeader, WaifuBottomBar
│           ├── screens/    # Chat, Assistant, Brain, BrainGraph, Tools, Control, SettingsTree, AI Calls, Files, Browser, etc.
│           └── theme/      # WaifuThemeTokens, WaifuGridBackdrop, WaifuThemeModifiers, WaifuPersona
└── core/                   # Shared core utilities and domain models
```

## Build & CI

Build the debug APK locally with Gradle:

```bash
./gradlew assembleDebug
```

GitHub Actions (`Android CI (Debug Build)`) runs on every pull request and push to `main`.

### Downloading the Debug APK

Debug APKs are currently published as workflow artifacts rather than GitHub Releases:

1. Open **Actions** → **Android CI (Debug Build)** on the latest `main` run.
2. Under **Artifacts**, download **`project-waifu-debug-apk`** (extract the ZIP to get `app-debug.apk`). `project-waifu-room-schemas` contains Room schema JSON files, not an APK.

## Security Notes

- Least-privilege `AndroidManifest.xml` using explicit `<queries>` instead of `QUERY_ALL_PACKAGES`.
- All remote channel commands (e.g., Telegram Bot DMs) enforce owner-only lock (`TELEGRAM_OWNER_ID`) and never bypass confirmation gates.
