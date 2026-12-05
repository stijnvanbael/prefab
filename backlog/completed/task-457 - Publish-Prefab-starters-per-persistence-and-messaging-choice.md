---
id: TASK-457
title: Publish Prefab starters per persistence and messaging choice
status: Done
assignee: []
created_date: '2026-12-02 12:00'
labels:
  - dx
  - build
milestone: m-11
dependencies:
  - TASK-024
  - TASK-448
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Split off from TASK-024, which delivered the BOM. With the BOM an application declares each Prefab artifact without a
version, but still lists `prefab-core`, the persistence module, the messaging module and the test module itself.
Provide a starter (or a small set, one per persistence/messaging choice) that brings `prefab-core` plus what every
application needs, so the dependency list shrinks further.

Owner decision 2026-12-02: starters may follow in 1.x. Settle TASK-448 first: a starter should bring what `prefab-core`
no longer brings (web stack, actuator, error handling), not duplicate its dependencies. The annotation processor and
`prefab-avro-processor` need `provided` scope and cannot travel through a starter, so the starter documentation keeps the
one processor snippet from `modules.md`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A starter brings `prefab-core` plus the dependencies every application needs
- [x] #2 The BOM manages the starters, and `BomTest` keeps covering them
- [x] #3 The benchmark template uses the starter and the scaffold (TASK-378) generates projects with it
- [x] #4 getting-started.md, modules.md, the readme and the cheat sheet use the starter
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Two dependency-only starters, `prefab-starter-postgres` and `prefab-starter-mongodb`, each bring `prefab-core`,
`prefab-rest` (which carries the web stack, actuator and error handling since TASK-448) and the persistence module.
They are managed by `prefab-bom` and `prefab-parent` (`BomTest` covers them through the release manifest) and listed in
`release/central-artifacts.txt`.

Decisions: no messaging starters, because `prefab-kafka`, `prefab-pubsub` and `prefab-sns-sqs` are single artifacts that
already bring `prefab-core`, and a persistence x messaging matrix would multiply artifacts. No test starter and no
processor starter, because `provided` and `test` scope do not travel through a transitive dependency. An application
without HTTP endpoints keeps declaring `prefab-core` plus the persistence module.

The benchmark template (and with it the scaffold in `WorkspaceFactory`) declares the persistence starter, and falls back
to `prefab-core` + `prefab-rest` when a task has no persistence module. Docs: readme, `modules.md`, `getting-started.md`,
cheat sheet, changelog. No recipe contains a pom snippet, so none changed.
<!-- SECTION:NOTES:END -->
