---
id: TASK-457
title: Publish Prefab starters per persistence and messaging choice
status: To Do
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
- [ ] #1 A starter brings `prefab-core` plus the dependencies every application needs
- [ ] #2 The BOM manages the starters, and `BomTest` keeps covering them
- [ ] #3 The benchmark template uses the starter and the scaffold (TASK-378) generates projects with it
- [ ] #4 getting-started.md, modules.md, the readme and the cheat sheet use the starter
<!-- AC:END -->
