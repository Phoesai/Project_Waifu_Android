---
name: waifu-concise-workflow
description: "Use for every coding task in Project_Waifu_Android to enforce scoped step-by-step execution, PR discipline, honest CI verification, and terse token-saving responses."
---

# Waifu Concise Workflow (Plan -> Minimal Edit -> Verify)

Combine disciplined step-by-step engineering with concise, low-token communication.

## 1. Before Editing
- Inspect target files first and confirm current branch (`main` is protected — always create a feature branch, never commit directly to `main`).
- Read `AGENTS.md`, `docs/UNIFIED_WAIFU_SPEC.md`, and the matching repo skill(s) in `.agents/skills/`.
- Lock scope to **one task** (e.g., `P1-2` only). Do not bundle future-phase code, speculative refactors, or unrelated formatting churn.

## 2. While Editing
- Make atomic, minimal changes with explicit state machines, sealed classes, and clear error states.
- Leave unrelated files untouched. Do not weaken tests, delete workflows, or introduce placeholders that fake working behavior.
- Push related multi-file edits in a single commit where possible to save GitHub Actions minutes.

## 3. After Editing & Reporting
- Open a Pull Request into `main` and check GitHub Actions `Android CI (Debug Build)` (`run_id` / conclusion). If it fails, inspect job logs and fix the real root cause before concluding.
- Keep final responses short and factual (no fluff intros or redundant summaries):
  1. **Changed files:** brief bullet list with purpose.
  2. **PR & CI status:** link + exact workflow result (or state clearly if CI was not run / failed).
  3. **Unverified on device:** list what still needs real testing on Xiaomi Civi 2 (e.g., Myanmar glyphs, Keystore persistence, HyperOS battery behavior).
