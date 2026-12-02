---
id: decision-021
title: Deliver agent guidance with a version-matched Maven plugin
date: '2026-12-02'
status: accepted
related_tasks:
  - TASK-350
  - TASK-344
  - TASK-345
  - TASK-346
  - TASK-378
  - TASK-379
---

## Context

The cheat sheet, recipes and reference docs live in this repository. An application only depends on published jars, so
its agent never sees them, and docs read from `main` can describe features the application's Prefab version lacks.
The guidance has to reach the project, match the Prefab version in use, update with it, load automatically in common
agents, load recipes only when relevant, and never overwrite what the developer wrote.

## Options considered

1. **Copy files by hand from GitHub.** Zero tooling, but nothing keeps the version in step and nobody can tell
   whether the copy is current.
2. **A resource jar unpacked with `maven-dependency-plugin`.** Version-matched, but the unpack step overwrites by
   name, has no notion of ownership, removal of dropped files or merging into `AGENTS.md`.
3. **Generate guidance from the annotation processor at compile time.** Always matches the processor, but writing
   into the source tree from a processor is surprising and racy; it also runs on every build, including CI.
4. **A Maven plugin that carries the guidance.** The plugin version is the guidance version, there is nothing to
   resolve, and it can implement ownership rules and updates itself.

## Decision

Publish `prefab-maven-plugin` with the goal `install-agent-guidance`. The plugin jar bundles the cheat sheet, task
recipes, reference docs and the example sources the recipes link to, copied from the repository at build time.
`mvn be.appify.prefab:prefab-maven-plugin:<version>:install-agent-guidance` works without a `pom.xml`.

- It writes only Prefab-owned files: `docs/prefab/**` (recorded in `docs/prefab/guidance-manifest.txt`), one
  instruction file per agent (`.claude/rules/prefab.md`, optionally Copilot and Cursor), and a block between two
  markers in `AGENTS.md`. Content outside the markers is never touched, `CLAUDE.md` is never touched, and a file that
  exists but was not installed earlier is skipped with a warning.
- Claude Code gets the cheat sheet and recipe index through `.claude/rules/` (loaded every session, no edit of the
  developer's `CLAUDE.md`). Other agents get an `AGENTS.md` pointer, which Codex, Copilot and Cursor read. Recipes stay
  in files agents open on demand.
- Updating is running the goal again with the new version: changed files are rewritten and files the new version no
  longer ships are removed, using the manifest. A project/plugin version mismatch produces a warning.
- Relative links are rewritten while installing so they keep resolving; recipe example sources move to
  `docs/prefab/sources/`.
- The benchmark's `installed` context calls the same installer, so it measures what users get.

## Consequences

- A new public artifact, which joins the Central release manifest.
- The plugin's example includes in `maven-plugin/pom.xml` have to follow the examples recipes link to;
  `AgentGuidanceBundleTest` fails in both directions.
- Scaffolding (TASK-378) and upgrade recipes (TASK-379) can call the installer instead of copying documents.
- The installed `docs/prefab/` adds about 600 KB of Markdown to a project; teams that do not want it committed can
  git-ignore it and rerun the goal in setup.
- Benchmark `recipes` stays the baseline (decision-014) until `installed` is recorded against it.
