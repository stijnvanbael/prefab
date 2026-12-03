---
id: task-024
title: Publish a Prefab BOM
status: Done
assignee: []
created_date: '2025-10-10 13:38'
updated_date: '2026-12-02 12:00'
labels:
  - dx
  - build
milestone: m-11
dependencies: []
priority: medium
ordinal: 500
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
An application now assembles Prefab from several artifacts (`prefab-core`, the annotation processor configuration,
`prefab-test`, persistence and messaging modules) and must keep their versions aligned. Provide a BOM so the `pom.xml` of
an application states the Prefab version once. The scaffold (TASK-378) should generate projects that use it.

The starters (a small set per persistence/messaging choice) were split off into TASK-457 on 2026-12-02: the owner
decision below makes only the BOM a 1.0 requirement, and a starter is only worth publishing once TASK-448 settles what
`prefab-core` itself brings.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A `prefab-bom` aligns all Prefab module versions
- [x] #2 The annotation processor setup is documented in one snippet (modules.md "Maven Dependency Snippet"); the starter part moved to TASK-457
- [x] #3 The benchmark template uses the BOM
- [x] #4 getting-started.md, modules.md, the readme and the cheat sheet use the BOM
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
1.0 scope (owner decision 2026-12-02): decision-020 lets generated-code support types change in any minor release, which is only safe when all Prefab artifacts share one version. The BOM is therefore required for 1.0; the starters may follow in 1.x.

Implementation (2026-12-02):
- New module `bom` (`prefab-bom`, packaging `pom`, no parent so an application can import it next to
  `spring-boot-starter-parent`) manages every Prefab dependency artifact at `${project.version}`. It is published with
  the other artifacts (`release/central-artifacts.txt`) and gets its version from `versions:set` like any reactor module.
  `prefab-maven-plugin` and `prefab-rewrite` are not dependencies and are not managed.
- `prefab-parent` keeps its own `dependencyManagement` rather than importing the BOM: the BOM is a reactor module, and
  importing it from the parent every module inherits would be circular. `BomTest` (api-boundary) keeps the two lists and
  the release manifest in sync.
- `benchmark/template/pom.xml` imports the BOM and declares artifacts without versions, so every benchmark task
  exercises it (no separate benchmark task needed).
- `UpgradePrefabDependencies` already raises the version of a `prefab-bom` import; `UpgradePrefabDependenciesTest` now
  covers it and shows that version-less Prefab dependencies stay untouched.
- Docs: readme quick start, `modules.md`, `getting-started.md`, cheat sheet. No recipe changed: none contains a pom
  snippet.
<!-- SECTION:NOTES:END -->
