---
# plasma-3jwe
title: Make Plasma consumable as a library, with docs for humans and agents
status: completed
type: feature
priority: normal
created_at: 2026-12-30T11:24:34Z
updated_at: 2026-12-30T15:18:28Z
---

Workspace layout (library root package, examples and bench as child packages), v0.1.0 tag, install instructions, user guide, generated API reference, llms.txt and an agent skill for library users.

## Checklist

- [x] Workspace layout: library at the root, examples and bench as members
- [x] Untrack the .claude/skills symlink (blood pkg refuses Git trees with links)
- [x] Declare and grant the .Scheduler capability
- [x] Verify consumption over Git from a separate package (lock, check, run, test)
- [x] templates/quickstart, docs/guide.md, docs/api.md generator, README install and docs sections
- [x] llms.txt and skills/plasma/SKILL.md
- [x] Push and tag v0.1.0
- [x] Verify `blood pkg add github:antonarhipov/plasma@v0.1.0` from GitHub

## Summary of Changes

Plasma installs with `blood pkg add github:antonarhipov/plasma@v0.1.0 --caps .Scheduler`;
verified from GitHub with the quickstart (lock, check, 2/2 tests, run to 0hard/0soft).
Fixes on the way: the tracked `.claude/skills` symlink blocked fetching; `.Scheduler` was
undeclared. Docs: `docs/guide.md`, `templates/quickstart`, generated `docs/api.md`, README
install and docs sections, `llms.txt`, `skills/plasma/SKILL.md`. Logo in `docs/logo`.
