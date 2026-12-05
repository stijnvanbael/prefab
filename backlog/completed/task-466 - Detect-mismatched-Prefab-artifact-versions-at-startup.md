---
id: TASK-466
title: Detect mismatched Prefab artifact versions at startup
status: Done
assignee: []
created_date: '2026-12-05 12:00'
labels:
  - api
  - diagnostics
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API audit of 2026-12-05 (decision-020).

The generated-code support tier may change in any minor release because generated code and the runtime must come from
the same Prefab version (decision-020). Nothing checks this: generated code from a 1.1 processor running against a 1.0
runtime fails late with `NoSuchMethodError` or `NoSuchFieldError`.

Have the processor record its version in the generated code (for example in the generated configuration) and have
the runtime compare it at startup, failing with a diagnostic that names both versions and the BOM. Adding this in 1.x
is compatible.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 An application whose generated code comes from a different Prefab version than its runtime fails at startup with an actionable message
- [x] #2 Matching versions start without a warning
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Analysis (2026-12-05):

- Applications put `prefab-annotation-processor` on the compile classpath (`provided`), so javac discovers it there.
  A mismatch arises when the processor gets an explicit version next to the BOM, when a module or library jar with
  generated code was built by another Prefab version, or when stale generated classes survive an upgrade.
- The processor cannot ask `prefab-core` for its version: on the compile classpath that may be the *runtime* core of
  another version. Each artifact therefore reads its own filtered `version.properties` from a package-unique path.
- Marker: the processor writes `META-INF/prefab/generated-code.properties` (`version=<processor version>`) to the
  class output once per compilation (main and test). Several markers on the classpath (modules, test classes, library
  jars) are all checked.
- Check: an `ApplicationContextInitializer` in `prefab-core` (`spring.factories`) compares every marker with the
  runtime version before any bean (generated ones included) is created, and throws a
  `PrefabConfigurationException` naming both versions, the marker location and the BOM, which the existing
  `PrefabConfigurationFailureAnalyzer` prints. No marker (code generated before this check existed) or an unknown
  runtime version means nothing to compare: the application starts silently.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `prefab-annotation-processor`: `GeneratedCodeMarker` writes `META-INF/prefab/generated-code.properties`
  (`version=<processor version>`) to the class output in the first round of each compilation. The version comes from
  the processor's own filtered `be/appify/prefab/processor/version.properties`; when that file is unfiltered (an IDE
  build without Maven), no marker is written. The file is written by hand, without `Properties.store`, so it carries
  no timestamp and builds stay reproducible.
- `prefab-core`: `GeneratedCodeVersionCheck`, an `ApplicationContextInitializer` registered in `spring.factories`,
  compares every marker on the classpath with `be/appify/prefab/core/version.properties` before any bean is created and
  throws a `PrefabConfigurationException` that lists each mismatched location; the existing
  `PrefabConfigurationFailureAnalyzer` prints it. Using an initializer rather than a bean means it also runs before the
  generated beans whose construction would hit the `NoSuchMethodError`.
- Only `version.properties` is filtered in both poms: other resources may contain `@` or `${...}` literally.
- Tests: `GeneratedCodeMarkerTest` (processor), `GeneratedCodeVersionCheckTest` (mismatch report with both versions,
  location and BOM; only mismatched locations listed; matching versions start without a warning; no marker; unknown
  runtime version). Verified end to end on `examples/showcase-inmemory`: `LocalApplicationSmokeTest` starts with the
  generated marker and fails with the report after the marker was edited to another version.
- Docs: troubleshooting (report row and section), generated artefacts §6.17, tier table in extension points §8.13,
  compatibility policy, developer guide index, cheat sheet, changelog.
- No benchmark task: a version mismatch cannot arise in a benchmark workspace, which builds against a single Prefab
  version through the BOM, and the change adds no annotation, generated type or API an agent would use. No recipe
  changes for the same reason.
<!-- SECTION:NOTES:END -->

