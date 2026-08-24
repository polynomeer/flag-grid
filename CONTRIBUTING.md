# Contributing

## Commit Rules
- Use one commit per logical work unit.
- Prefer Conventional Commit messages in the form `type(scope): summary`.
- Keep the subject line concise and action-oriented.
- If a change needs extra context, add a body that explains why.
- Avoid mixing unrelated refactors, formatting, and feature work in one commit.
- Do not include generated junk or personal local files in commits.

## Recommended Commit Types
- `feat`: add or change user-facing functionality
- `fix`: correct incorrect behavior
- `refactor`: improve structure without changing behavior
- `docs`: update documentation only
- `test`: add or change tests
- `chore`: setup, maintenance, or dependency changes

## Examples
- `chore(repo): initialize codex working rules`
- `docs(repo): add commit conventions`
- `feat(grid): add flag placement validator`
- `fix(parser): handle empty cell input`
