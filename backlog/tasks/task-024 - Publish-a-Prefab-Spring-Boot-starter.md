---
id: task-024
title: Publish a Prefab Spring Boot starter
status: To Do
assignee: []
created_date: '2025-10-10 13:38'
updated_date: '2026-11-29 12:00'
labels:
  - dx
  - build
dependencies: []
priority: medium
ordinal: 500
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
An application now assembles Prefab from several artifacts (`prefab-core`, the annotation processor configuration,
`prefab-test`, persistence and messaging modules) and must keep their versions aligned. Provide a BOM and a starter (or
a small set of starters per persistence/messaging choice) so the `pom.xml` of an application shrinks to a few
dependencies. The scaffold (TASK-378) should generate projects that use it.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A `prefab-bom` aligns all Prefab module versions
- [ ] #2 A starter brings `prefab-core` plus the dependencies every application needs; the annotation processor setup is documented in one snippet
- [ ] #3 The showcase or the benchmark template uses the starter
- [ ] #4 getting-started.md, modules.md and the cheat sheet use the starter
<!-- AC:END -->
