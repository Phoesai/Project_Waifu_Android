---
name: compose-cyberpunk-ui
description: "Use when building, refactoring, or polishing Jetpack Compose screens, themes, cards, navigation bars, typography, Myanmar Unicode text, or AICoreHUD visuals in Project_Waifu_Android. Not for backend-only or CI-only edits."
---

# Compose Cyberpunk UI Polish (`Project_Waifu_Android`)

Keep UI work lightweight (smooth 60fps on Xiaomi Civi 2, 8 GB RAM), readable, and strictly faithful to `docs/UNIFIED_WAIFU_SPEC.md`.

## 1. Persona Theme Tokens (Exact Palette)
Animate theme transitions smoothly with `animateColorAsState`; expose glass colors via `CompositionLocal`.

| Persona ID | Theme Name | Primary | Secondary / Glow | Bg / Surface | Active Chip (bg / text / border) |
|---|---|---|---|---|---|
| `alice` | Golden Integrity | `#06B6D4` | `#E5B842` / `#00F0FF` | `#050B14` / `#071322` | `#053345` / `#CEFAFE` / `#00D3F2` |
| `zero_two` | Crimson Darling | `#F43F5E` | `#FF2D55` / `#FF2D55` | `#140508` / `#22080F` | `#4D0218` / `#FFCCD3` / `#FF637E` |
| `mikasa` | Steel Guardian | `#CBD5E1` | `#94A3B8` / `#F8FAFC` | `#0D1117` / `#161B22` | `#1E293B` / `#F8FAFC` / `#CBD5E1` |

- **Glass Panels:** `18.dp` radius, `1.dp` translucent border; gradients: cyan `#061A2A -> #020E18`, gold `#261C06 -> #120D02`, crimson `#260812 -> #140309`, steel `#141A24 -> #0A0E14`.
- **Bottom Nav:** Fixed 5 tabs (`CHAT`, `ASSISTANT`, `BRAIN`, `TOOLS`, `CONTROL`), `#020712` @ 95% alpha, `1.dp` top border, active persona accent highlight.

## 2. `AICoreHUD` (All 8 States Wired)
Build with pure Compose `Canvas` orbital rings + core glow + 17-bar symmetric waveform (no heavy shaders or 3D libraries).
- `IDLE` `#22D3EE` · `LISTENING` `#00F0FF` · `THINKING` `#FBBF24` · `SPEAKING` (active persona primary)
- `EXECUTING` `#F43F5E` · `WAITING_APPROVAL` `#FBBF24` · `SUCCESS` `#10B981` · `ERROR` `#EF4444`

## 3. Mobile Layout, Performance & Honesty Rules
- **Edge-to-Edge & Insets:** Apply `enableEdgeToEdge()`, dark system bars, `safeDrawingPadding()`, `navigationBarsPadding()` on bottom bars, and `imePadding()` on chat inputs so HyperOS gesture bars never overlap controls.
- **Touch Targets & Contrast:** Minimum `48.dp` touch target for interactive controls; maintain high contrast text on dark glass (never dim cyan-on-dark labels below legibility).
- **Compose Hygiene:** Keep `LazyColumn` items keyed (`key = { ... }`), prefer `remember` / `derivedStateOf` for animation state, and avoid allocating `Brush`/lists inside rapid `Canvas` draw passes.
- **Myanmar Unicode:** Render standard Myanmar Unicode only (never Zawgyi). Give Burmese lines slightly generous line-height to avoid clipping ascenders/descenders (`ေ`, `ျ`, `ြ`, `ု`, `ူ`). Put font `.ttf` files only in `res/font/` — keep `.md` notes in `docs/fonts/` (aapt2 rejects non-font files in `res/font/`).
- **No Fake Telemetry:** Never display hardcoded `"SYNC 99.8%"`, fake battery %, fake `"CONNECTED ✓"`, or fake `"granted"` badges. Show real state (`SAVED`, `NOT SET`, `KEYS 0/3`, or honest task placeholder labels).
- **Approval & Chat UX:** User bubble right-aligned gold glass; assistant bubble left-aligned persona-tinted glass; render Markdown cleanly. Delegation/Approval cards must make **Cancel** clearly distinct and unconditionally abort.
