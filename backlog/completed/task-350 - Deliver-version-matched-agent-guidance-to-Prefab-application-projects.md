---
id: TASK-350
title: Deliver version-matched agent guidance to Prefab application projects
status: Done
assignee: []
created_date: '2026-11-20 20:14'
labels:
  - agents
  - documentation
  - dx
dependencies:
  - TASK-344
  - TASK-346
priority: high
type: feature
ordinal: 195000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
All Prefab documentation lives in the framework repository under backlog/docs. An AI agent working in a user's application never sees it; the application only depends on the published jars. Even agent material written specifically for Haiku (cheat sheet TASK-344, recipes TASK-346) is useless unless it reaches the user's project.

It must also match the Prefab version the application uses. Docs on main can describe features that aren't released yet, or drop ones the user still relies on, and a model can't tell the difference.

This task gets the agent guidance into application projects with minimal setup, in a form that common coding agents (Claude Code, Copilot, Cursor and similar) pick up automatically, and that loads detailed recipes only when needed rather than all at once.

Related: TASK-125 (how agents discover Prefab), TASK-314 (public docs site, a candidate host for an llms.txt-style entry point) and TASK-345 (per-project generated context, which this guidance should point to).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A developer can add the Prefab agent guidance to a new or existing application project with a single documented step
- [x] #2 The guidance delivered matches the Prefab version the project depends on, and updating Prefab gives a documented way to update the guidance
- [x] #3 Claude Code loads the cheat sheet automatically and loads recipes only when relevant; at least one other common coding agent is supported or its setup is documented
- [x] #4 Project-specific instructions the developer has written are never overwritten
- [x] #5 The delivered guidance points agents to the generated per-project context file (TASK-345)
- [x] #6 Setup is documented in the readme and getting-started guide, and the TASK-343 benchmark uses this same delivery path
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- Decision: [decision-021](../decisions/decision-021%20-%20Deliver-agent-guidance-with-a-version-matched-Maven-plugin.md). New module `maven-plugin` publishes `prefab-maven-plugin` (added to `release/central-artifacts.txt`, CI plan test maps the `maven-plugin` packaging to `jar`).
- Goal `install-agent-guidance` (no `pom.xml` needed): `mvn be.appify.prefab:prefab-maven-plugin:<version>:install-agent-guidance`. Properties: `prefab.agent.directory`, `prefab.agent.targets` (`claude,agents` default; `copilot`, `cursor` optional).
- The bundle (cheat sheet, `backlog/docs` reference docs, recipes, and the example sources recipes link to) is copied into the jar from the repository at build time, so the plugin version is the guidance version (#2). The example include list lives in `maven-plugin/pom.xml`; `AgentGuidanceBundleTest` fails when a recipe links an example that is not bundled and when a bundled example is no longer linked.
- Installed files (#1, #3, #5): `docs/prefab/**` plus `docs/prefab/guidance-manifest.txt`, `.claude/rules/prefab.md` (cheat sheet + recipe index; auto-loaded by Claude Code; recipes are plain files opened on demand), and an `AGENTS.md` block for Codex/Copilot/Cursor. Both the rules file and the block point to `target/prefab/agent-context.md` (TASK-345). Copilot and Cursor can get full instruction files through `prefab.agent.targets`.
- Safety (#4): only Prefab-owned files are written; `AGENTS.md` is edited only between the begin/end markers (damaged markers: skipped with a warning); `CLAUDE.md` is never touched; an existing file that was not installed by Prefab (not in the manifest, no generated marker) is skipped with a warning. Updating rewrites, removes files the new version dropped (manifest) and warns when the project's `be.appify.prefab` dependency version differs from the plugin version.
- Links are rewritten during install (`LinkRebaser`) so recipes, the rules file and docs keep resolving; example sources live in `docs/prefab/sources/`.
- Benchmark (#6): new context `installed` (`agentGuidance` key in `context.yml`) runs the same `AgentGuidanceInstaller`; `WorkspaceFactoryTest` covers it. `recipes` remains the baseline (decision-014); recording `installed` against it is a follow-up run, not done here (needs model access).
- Docs: readme, getting-started ("Guidance for AI coding agents"), developer guide, modules, generated-artefacts §6.12, benchmark, CONTRIBUTING, CHANGELOG. The cheat sheet no longer tells users to copy it by hand and no longer mentions repository paths.
- No new recipe or benchmark task: this is delivery tooling, not an application-facing behaviour an agent has to learn (the cheat sheet is what the plugin ships). CI "documentation contracts" now also runs the plugin's bundle/installer tests.
<!-- SECTION:NOTES:END -->
