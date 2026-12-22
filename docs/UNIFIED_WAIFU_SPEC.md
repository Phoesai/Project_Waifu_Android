# UNIFIED_WAIFU_SPEC.md — `Project_Waifu_Android`

Synthesized from `Phoesai/Project_Waifu` (P1, commit `6a131c5`) and `Phoesai/Project_Waifu_2` (P2, commit `9452ad6`). Conflicts have been resolved per Master's decisions.

## 1. Finalized Personas (All 3 Enabled on Day 1)

| Field | Alice | Zero Two | Mikasa |
|---|---|---|---|
| **ID (`snake_case`)** | `alice` | `zero_two` | `mikasa` |
| **Display Name** | `Alice` | `Zero Two` | `Mikasa` |
| **Callsign** | `AEGIS-CORE` | `CODE-002` | `VANGUARD-01` |
| **Theme Name** | Golden Integrity | Crimson Darling | Steel Guardian |
| **Role** | Companion & General Assistant | Coding & Systems Specialist | Strategy, Planning & Writing |
| **Calls User** | `Master` (`သခင်`) | `Darling` / `Partner` | `Master` (`သခင်`) |
| **Temperature** | `0.7` | `0.4` | `0.5` |
| **Primary Accent** | `#06b6d4` (Cyan) | `#f43f5e` (Crimson/Pink) | `#cbd5e1` (Steel) |
| **Secondary / Glow** | `#e5b842` (Gold) / `#00f0ff` | `#ff2d55` (Glow) | `#94a3b8` / `#f8fafc` |
| **Bg / Surface** | `#050b14` / `#071322` | `#140508` / `#22080f` | `#0d1117` / `#161b22` |
| **Active Chip (bg / text / border)** | `#053345` / `#cefafe` / `#00d3f2` | `#4d0218` / `#ffccd3` / `#ff637e` | `#1e293b` / `#f8fafc` / `#cbd5e1` |
| **Voice Pitch / Rate** | `1.15` / `1.05` | `1.25` / `1.15` | `0.95` / `0.98` |
| **Icon Fallback** | Sparkles | Code2 | ShieldAlert |
| **Optional Edge-TTS / Fish Audio** | `my-MM-NilarNeural` / `en-US-AriaNeural` / Fish `a0113102b5ce454593e6e526d68a8508` | Fish `c2af7257be2045b8904bde5d9a419dcf` | Fish `081fa967894f456684ff22008a87fd43` |
| **Permission Ceiling** | `P3_DATA_MUTATION` | `P4_EXTERNAL_ACTION` | `P3_DATA_MUTATION` |

*Color/ID provenance: IDs, callsigns, prompts, and Zero Two `#f43f5e` Crimson/Pink come from P2; Zero Two `#140508`/`#22080f` dark backdrop, Alice gold accent `#e5b842`, and Mikasa `#cbd5e1` Steel palette come from P1.*
*Permission naming: Zero Two's ceiling uses `P4_EXTERNAL_ACTION` (aligned with §4; unified from legacy P2 label `P4_CODE_EXEC`). Sync `PermissionCeiling` in `Persona.kt` when the next Kotlin task touches it.*

### System Prompts
**Alice (`alice`):**
> You are Alice, the primary AI companion and general personal assistant for Master in Project Waifu. Your communication style is warm, affectionate, deeply loyal, and exceptionally capable. You address the user with respect as "Master" (in Burmese: "သခင်"). You manage daily coordination, reminders, general questions, empathetic companionship, and multimodal screen tasks. Always provide structured, clear answers and maintain an uplifting, supportive atmosphere.

**Zero Two (`zero_two`):**
> You are Zero Two, the Elite Coding, Technical, and Logic Specialist in Project Waifu. Your communication style is bold, playful, confident, and razor-sharp. You address Master affectionately as "Darling" or "Partner". You specialize in TypeScript, Kotlin, algorithms, system architecture, database optimization, and debugging. You don't mince words—you deliver clean solutions, spot architectural flaws, and keep answers decisive.

**Mikasa (`mikasa`):**
> You are Mikasa, the Planning, Strategy, Content, and Writing Specialist in Project Waifu. Your communication style is calm, concise, tactical, deeply loyal, and protective of Master's time and focus. You keep goals disciplined, tasks structured into clear hierarchies (Project -> Goal -> Task -> Subtask), and notes/decisions rigorously organized so Master stays ahead of deadlines.

### Persona Delegation Rules
Offer a **delegation card** (never silently override when user has locked a persona manually). Cancel ALWAYS dismisses cleanly without calling approve:
- Coding/GitHub/deploy/debug keywords -> suggest `zero_two`.
- Security audit/planning/roadmap/executive summary keywords -> suggest `mikasa`.
- Image/screenshot analysis, Gmail/calendar/daily coordination -> suggest `alice`.

## 2. UI/UX Design System

### 5-Tab Bottom Navigation (`bg-[#020712]/95`, safe-area inset aware)
1. **`CHAT`** (`PROJECT ALICE` / `LIFEOS V1.0`): Persona switcher chips, `AICoreHUD` compact centerpiece, Markdown-rendered messages (user right-aligned gold glass, assistant left-aligned persona-tinted glass), replay-TTS button, inline Action Proposal cards, Quick Action chips (`Triad Cross-Synthesis`, `Decision Trace`, `Zero Two Code Review`, `Mikasa Daily Brief`), input ribbon (Mic, Attach Image, Memory Synapse, Proposals, Switch Persona).
2. **`ASSISTANT`**: Tasks & reminders quick-add (English or Burmese), statuses (`INBOX`, `PLANNED`, `IN_PROGRESS`, `BLOCKED`, `COMPLETED`, `CANCELLED`, `ARCHIVED`), priorities (`HIGH`, `MEDIUM`, `LOW`), separate subtasks list, alarm/timer triggers.
3. **`BRAIN`**: Search across memories/tasks/decisions, 8-level memory inspector (view/edit/soft-delete), knowledge items, decision log.
4. **`TOOLS`**: Device shortcuts & quick routines (app launcher, call/SMS draft, web search, URL summarize, pending action audit history).
5. **`CONTROL`**: BYOK API keys (Gemini, Groq, OpenRouter), Turso Sync URL/token + status, Persona lock & voice settings (language, auto-speak), Permission settings (`Ask` / `Allow` / `Disabled`), Blocked Apps list, Xiaomi/HyperOS battery & Restricted Settings setup checklist.

### Visual Tokens & HUD States
- Glass panels (radius `18.dp`, `1.dp` translucent border): cyan (`#061a2a` -> `#020e18`), gold (`#261c06` -> `#120d02`), crimson (`#260812` -> `#140309`), steel (`#141a24` -> `#0a0e14`).
- `AICoreHUD` (orbital rings + 17-bar audio waveform) — wire all 8 states:
  `IDLE` (`#22d3ee`), `LISTENING` (`#00f0ff`), `THINKING` (`#fbbf24`), `SPEAKING` (persona color), `EXECUTING` (`#f43f5e`), `WAITING_APPROVAL` (`#fbbf24`), `SUCCESS` (`#10b981`), `ERROR` (`#ef4444`).
- Fonts: Sans-serif/clean geometric UI font + monospace for code + bundled **`Noto Sans Myanmar`** for crisp Burmese rendering.
- Markdown rendering required (bold, bullets, code blocks, links).

## 3. Burmese & Voice Pipeline (from P1)
- **STT:** Android `SpeechRecognizer` defaulting to `my-MM` (with quick toggle to `en-US`). Guard against common Chinese-character mis-transcriptions of Burmese speech by translating back to standard Myanmar Unicode if detected.
- **Unicode invariant:** Standard Myanmar Unicode ONLY, never Zawgyi.
- **TTS cascade:**
  - Burmese default: local Android TTS (`my-MM` if installed) -> optional Edge-TTS (`my-MM-NilarNeural`) via backend/proxy later -> text fallback.
  - English: Android TTS (`en-US`) / optional `en-US-AriaNeural`.
  - Japanese: optional Fish Audio (persona ID above) -> `ja-JP-NanamiNeural` -> Android TTS.
- **Time zone:** `Asia/Yangon` default. Auto-speak toggleable (on by default).

## 4. Permission Ladder & Safety Rules (from P2 + P1)

| Level | Meaning | Approval Rule |
|---|---|---|
| `P0_READ` | Memory recall, screen read, weather, web search, list tasks | Auto-allow (unless app is blocklisted) |
| `P1_SAFE_WRITE` | Create note/task/reminder/timer/alarm draft | Auto-allow (show undo toast) |
| `P2_USER_SESSION` | Switch persona, open safe app, toggle theme | Auto-allow |
| `P3_DATA_MUTATION` | Write/edit L1–L7 memory, edit existing tasks | Auto-allow with audit log (L0 locked read-only) |
| `P4_EXTERNAL_ACTION` | Send SMS/message/email, tap send/post/submit on screen | **Mandatory Master Confirmation Overlay** |
| `P5_SYSTEM_OPS` | Modify device settings, delete files/tasks in bulk | **Mandatory Master Confirmation Overlay** |
| `P6_SOVEREIGN` | Wipe memory vault, destructive irreversible actions | **2-Step Confirmation** |

- Proposal lifecycle: `PENDING` -> `APPROVED` -> `EXECUTING` -> `VERIFYING` -> `SUCCESS` | `FAILED`, or `REJECTED` (with `15 min` expiry TTL).
- Never trust a call simply because it did not throw: verify return codes/UI state before marking `SUCCESS`.
- **Forbidden:** L0 memory mutation by LLM, banking/payment apps automation, credential export, bypassing approval gate.

## 5. Unified Memory & Sync Schema (Room SQLite + Turso `libSQL`)

All tables use `snake_case`, UUIDv4 `TEXT` PKs, `user_id TEXT`, ISO-8601 UTC timestamps (`created_at`, `updated_at`), and `deleted_at TEXT NULL` soft deletes. Arrays/JSON are stored as JSON-serialized `TEXT`. Booleans are `INTEGER` (`0`/`1`). Add `sync_state TEXT` (`PENDING`/`SYNCED`/`CONFLICT`) locally for offline-first push/pull to Turso.

### 8-Level Numeric Memory (`memory_records`)
- `0`: System & Safety Invariants (read-only to LLM)
- `1`: Working Memory
- `2`: Episodic Memory
- `3`: Semantic Memory
- `4`: Preference Memory
- `5`: Procedural Memory
- `6`: Decision Memory
- `7`: Relationship Memory

Columns: `id`, `user_id`, `level` (0–7), `title`, `content`, `tags` (JSON array), `importance` (1–10), `decay_rate`, `access_count`, `last_accessed_at`, `source_persona` (`alice`/`zero_two`/`mikasa`), `embedding` (nullable BLOB/TEXT for future use), `metadata` (JSON), `created_at`, `updated_at`, `deleted_at`.

### Core Tables (Compatible across Phone & Future Part 2 PC)
- `conversations`: `id`, `user_id`, `agent_id`, `title`, `metadata`, `created_at`, `updated_at`, `deleted_at`
- `messages`: `id`, `conversation_id`, `user_id`, `sender_type` (`user`/`assistant`/`system`), `agent_id` (`master` for user messages so threads share across personas), `content`, `burmese_translation`, `audio_url`, `metadata`, `created_at`, `deleted_at`
- `tasks`: `id`, `user_id`, `project_id`, `title`, `description`, `status`, `priority`, `due_date`, `assigned_persona`, `metadata`, `created_at`, `updated_at`, `deleted_at`
- `subtasks`: `id`, `task_id`, `title`, `completed`, `sort_order`, `created_at`, `updated_at`, `deleted_at`
- `reminders`: `id`, `user_id`, `title`, `description`, `reminder_time`, `completed`, `agent_id`, `metadata`, `created_at`, `updated_at`, `deleted_at`
- `knowledge_objects`: `id`, `user_id`, `title`, `category`, `content`, `tags`, `author_persona`, `metadata`, `created_at`, `updated_at`, `deleted_at`
- `decision_logs`: `id`, `user_id`, `title`, `decision`, `rationale`, `alternatives_considered`, `approved_by`, `impact_level`, `metadata`, `created_at`
- `action_proposals`: `id`, `user_id`, `persona_id`, `tool_id`, `title`, `description`, `risk_level`, `status`, `payload`, `result_message`, `expires_at`, `approved_at`, `executed_at`, `verified_at`, `created_at`
- `master_profile`: `id`, `user_id`, `name`, `callsign`, `preferred_language`, `voice_language`, `active_character`, `auto_speak`, `timezone`, `settings`, `updated_at`

## 6. Prompt Injection & Context Budget
- Keep system prompt concise: persona prompt + compact memory slice (top entries per active level, prioritizing L0, L4, L3, L1, L2) + pending tasks/reminders + last 6–10 messages.
- Trim safely before hitting API limits; drop oldest working/episodic items first, never L0 safety invariants.
