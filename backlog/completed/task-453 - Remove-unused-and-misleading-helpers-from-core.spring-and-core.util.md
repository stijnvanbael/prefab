---
id: TASK-453
title: Remove unused and misleading helpers from core.spring and core.util
status: Done
assignee: []
created_date: '2026-12-01 12:00'
labels:
  - cleanup
  - refactoring
  - api-boundary
milestone: m-11
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API boundary scan (decision-020).

- `core.util.ServiceLocator` and `core.spring.SpringServiceLocator` (a `@Component` picked up by
  `PrefabCoreConfiguration`'s component scan) have no users in Prefab, the examples or generated code. Delete them.
- `core.spring.Page` is a record that implements `org.springframework.data.domain.Page` under the same simple name,
  inviting wrong imports in applications. Decide whether it is API (then rename, for example `PrefabPage`) or
  generated-code support (then mark it).
- `core.spring.StorageService` is a public `@Component` that writes uploads to `deleteOnExit` temp files and throws a
  bare `RuntimeException`. Decide whether it is API (then document the lifecycle, throw a specific exception and
  consider an SPI for other storage), or internal.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `ServiceLocator` and `SpringServiceLocator` are removed
- [x] #2 `Page` and `StorageService` are assigned a decision-020 tier and changed accordingly
- [x] #3 Removals and renames are listed in `CHANGELOG.md`
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

## Analysis

- `ServiceLocator` and `SpringServiceLocator` had no users in Prefab, the examples, generated code or docs; deleted.
- `Page` is the return type of generated test-client list methods and shows up in application tests (the showcase
  `ProductListIntegrationTest`), so it is **API**. Renamed to `PrefabPage` (already `@PrefabApi`) so it cannot be
  imported by mistake for `org.springframework.data.domain.Page`. Breaking, so the recipe `RenamePage` (part of
  `UpgradePrefab`) renames imports and usages.
- `StorageService` is only called by generated services (`BinaryPlugin`), has a package-private constructor and no
  configuration, so it is **generated-code support** (already marked). The guide wrongly promised configurable
  local/S3/GCS backends; corrected. It now throws `UncheckedIOException` (still a `RuntimeException`, so non-breaking)
  and its Javadoc states the lifecycle (temporary file, deleted on JVM exit). No storage SPI: no demand, and the
  tiering rules say to add one when a real need appears.

## Implementation

- Removed the locator types; fixed the `PrefabCoreConfiguration` Javadoc.
- Renamed `Page` → `PrefabPage` in core, the test-client writers, the polymorphic expected client and the showcase
  test; updated `built-in-types.md`, `developer-guide.md`.
- Added the `RenamePage` recipe with before/after tests; listed it in `upgrading.md`; `ServiceLocator` removal is
  listed there as not automated.
- `StorageService`: `UncheckedIOException`, Javadoc, test for the failure path; corrected `feature-guides.md` and
  `built-in-types.md`.
- CHANGELOG entries for all three changes (Breaking Changes, each with `Recipe:` or `Not automated:`).
- No cheat-sheet or recipe entry mentions these types, so none needed an update; generated agent context is unchanged
  (only the test client's type name differs).

## Verification

- `mvn -q -pl core,annotation-processor,rewrite -am` focused tests (`StorageServiceTest`, `RenamePageTest`,
  `UpgradePrefabRecipeTest`, polymorphic and get-list processor tests) and the full `annotation-processor` suite pass.
- `mvn -q -DskipTests install` compiles every module, including the examples.
- Container-based integration tests were not run locally; CI covers them.
