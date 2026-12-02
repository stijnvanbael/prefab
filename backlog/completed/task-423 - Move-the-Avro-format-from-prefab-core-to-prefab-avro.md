---
id: TASK-423
title: Move the Avro format from prefab-core to prefab-avro
status: Done
assignee: []
created_date: '2026-11-29 16:00'
updated_date: '2026-12-02 07:34'
labels:
  - events
  - avro
  - breaking-change
milestone: m-11
dependencies:
  - TASK-408
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Phase 2 of decision-015. TASK-408 puts Avro behind the serialization format contract but leaves it in `prefab-core`,
so every application still carries `org.apache.avro`. Move the package `be.appify.prefab.avro.format` and the rest of
the Avro runtime to `prefab-avro` without renaming anything, so `format = AvroFormat.class` keeps compiling and only
the dependency changes. `prefab-core` cannot depend on `prefab-avro` during a transition (`prefab-avro` depends on
core), so this breaking change is included in the Prefab 1.0 milestone.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `be.appify.prefab.avro.format` and all Avro runtime code live in `prefab-avro`; `prefab-core` no longer depends on `org.apache.avro` or Confluent serializers
- [x] #2 Applications using `AvroFormat` compile without source changes once `prefab-avro` is on the classpath
- [x] #3 A missing `prefab-avro` dependency fails at compile time with an error naming the module
- [x] #4 Release notes, the Avro recipe, cheat sheet entry and module docs state the new dependency
<!-- AC:END -->

## Analysis

<!-- SECTION:ANALYSIS:BEGIN -->
- Move the Avro format, Avro-specific Kafka schema-registry support, Avro tree conversion, and Avro-specific transport
  setup into `prefab-avro`; keep compile-time annotations in `prefab-core` because they have no Avro runtime types.
- Keep generic transport and event-registry code format-agnostic so `prefab-core` can drop Avro and Confluent runtime
  dependencies without changing the existing `AvroFormat` FQCN.
- Add compile-time diagnostics for a missing `prefab-avro` runtime dependency, and update module guidance, Avro recipe,
  cheat sheet, and release notes. The breaking change is included in the Prefab 1.0 milestone.
<!-- SECTION:ANALYSIS:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- 1.0 scope (owner decision 2026-12-02): Avro moves out of `prefab-core` in 1.0.
- Moved the Avro runtime and Avro-specific transport/versioning tests into `prefab-avro`, removed Avro and Confluent
  runtime dependencies from `prefab-core`, and kept the `AvroFormat` fully qualified name unchanged.
- Added Spring and non-Spring format registration from `prefab-avro`, updated affected transport construction and test
  dependencies, and added compile-time diagnostics for missing Avro processor/runtime modules.
- Updated the Avro dependency guidance and unreleased breaking-change notes for the planned 1.0 release.
- Extended the existing Avro benchmark acceptance test to check that the runtime format is registered.
- Clarified the missing-runtime diagnostic to name the `prefab-avro` module consistently for legacy serialization
  and compiler-option selection, and covered both paths.
- CI exposed a stream-state test fixture that still assumed Avro was in core; updated it to supply an Avro stub only
  for the missing-processor scenario.
- CI also exposed in-memory messaging fixtures missing the new `SerializationFormats` dependency; registered JSON
  formats in all three affected test runners.
- Verification: all reactor modules and their tests compile; focused processor, runtime, downstream, recipe, and
  in-memory showcase tests pass. Container-dependent tests were not run because their images are not permitted locally.
- The complete annotation-processor suite passes, including the corrected stream-state format tests.
- The affected in-memory suites pass locally (21 tests); container-dependent suites were not run under the local
  container image policy.
<!-- SECTION:NOTES:END -->
