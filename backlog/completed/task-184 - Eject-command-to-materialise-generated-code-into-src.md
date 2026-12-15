---
id: TASK-184
title: Eject command to materialise generated code into src
status: Done
assignee: []
created_date: '2026-05-08'
updated_date: '2026-12-15 08:00'
labels: []
dependencies: []
priority: medium
ordinal: 148000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Developers fear being trapped by a code generator when it cannot handle an edge case. Implement a
`prefab:eject` Maven plugin goal (analogous to Create React App's `eject` command) that permanently
moves all generated artefacts — controllers, services, repositories, request/response records, and
migration scripts — from `target/generated-sources` into `src/main/java` and `src/main/resources`.

After ejecting, the Prefab annotations are stripped from the domain record (or left as inert markers,
since the processor is removed), the `prefab-annotation-processor` dependency is removed from
`pom.xml`, and the project compiles and runs identically to before without any Prefab involvement.

This gives teams full confidence to adopt Prefab for speed knowing they can always exit cleanly
without a painful rewrite.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `mvn prefab:eject` copies all generated sources from `target/generated-sources` into the matching package under `src/main/java` (generated test sources go to `src/test/java`)
- [x] #2 Generated migration scripts are copied to `src/main/resources/db/migration`
- [x] #3 The goal removes the `prefab-annotation-processor` dependency from `pom.xml` automatically
- [x] #4 The goal removes the Prefab annotations that only the annotation processor reads from the domain record so the file still compiles cleanly; annotations the Prefab runtime reads (`@Aggregate`, `@Event`, ...) stay as inert markers
- [x] #5 The project builds and all tests pass after ejecting with no changes required from the developer
- [x] #6 Files that already exist in `src/main/java` (manual overrides) are never overwritten; a warning is printed instead
- [x] #7 The goal is idempotent: running it twice produces no additional changes
- [x] #8 A dry run (`-Dprefab.eject.dryRun=true`) prints what would be moved/modified without making any changes
- [x] #9 Developer Guide documents the eject workflow with a step-by-step guide and a note on what it means to eject (one-way operation)
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Decision: [decision-038](../decisions/decision-038%20-%20Eject-from-code-generation-with-a-Maven-goal.md).

- **Goal:** `EjectMojo` (`prefab:eject`, not bound to a phase, forks to `test-compile`). Logic lives in the package
  `be.appify.prefab.maven.eject`: `Ejector` (orchestration), `FileEjector` (copy without overwrite, idempotent),
  `AnnotationStripper` (javac tree API, retention decides what is stripped), `PomCleaner` (text edit of the pom).
- **Deviation from AC #4:** annotations with run-time retention (`@Aggregate`, `@Event`, `@Versioned`, `@PreviousName`,
  `@Default`, `@StreamState`) are kept. The Prefab runtime reads them (event versioning, schema evolution), so removing
  them would change behaviour, which contradicts AC #5. Processor-only annotations (`SOURCE`/`CLASS` retention) are removed,
  with the imports they needed.
- **Scope beyond the AC:** generated test sources, `mongo/migration`, `asyncapi.json` and `full-text.properties` are
  ejected too, and `prefab-avro-processor` leaves the pom; without them the ejected project does not build or behaves differently.
  The runtime dependencies stay: the generated code calls them.
- **Verified:** unit tests per class plus `EjectMojoTest`; the minimal application ejects, builds and passes its
  integration test with no processor, and a second run reports "already ejected" (also a CI step); the benchmark task
  `maintenance-eject-code-generation` validates (reference passes, starter fails).
- **Harness:** a reference `pom.xml` now has its placeholders filled by `ReferenceAgent`.
- **Docs:** generated-artefacts §6.19 (step-by-step workflow), cheat sheet row, recipe `eject-generated-code`, changelog.
  No breaking change or deprecation, so no upgrade recipe.
<!-- SECTION:NOTES:END -->
