# AGENTS.md

## Project Context
- This repository is currently in an early setup state.
- The main source artifact in the workspace is `FlagGrid_상세설계서.docx`.
- Unless the user requests otherwise, treat the design document as the source of truth for future implementation work.

## Working Rules
- Use Korean for user-facing explanations unless the user switches languages.
- Prefer small, reversible changes over broad speculative edits.
- Do not modify or rename the design document unless the user explicitly asks for it.
- Keep generated noise out of git. Update ignore rules when new local artifacts appear.
- When architecture, auth, storage, realtime, or operations policy materially changes, add or update an ADR in the same work unit.

## Commit Policy
- Make commits by logical work unit, not by elapsed time.
- Keep each commit focused on one purpose that can be explained in one sentence.
- Stage only files related to the current work unit.
- Use Conventional Commit style summaries when possible.
- Suggested format: `type(scope): summary`

## Standard Commit Types
- `feat`: user-facing feature work
- `fix`: bug fixes
- `refactor`: internal restructuring without behavior change
- `docs`: documentation changes
- `test`: test additions or updates
- `chore`: tooling, setup, or maintenance changes

## Before Commit
- Confirm the changed files match a single work unit.
- Check for accidental unrelated files such as `.DS_Store`.
- Write a commit message that states what changed, not how you felt about it.
