---
id: TASK-456
title: Check binary compatibility of the API tier of runtime artifacts
status: Done
assignee: []
created_date: '2026-12-02 10:00'
labels:
  - api
  - architecture
  - api-boundary
milestone: m-11
dependencies:
  - TASK-367
  - TASK-454
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Follow-up of TASK-454 (acceptance criterion #4). TASK-454 marks the tiers of the runtime artifacts (`@PrefabApi`,
`@GeneratedCodeSupport`, `@Incubating`, `@PrefabInternal` in `be.appify.prefab.core.api`) but TASK-367, which
introduces the build step that compares the marked API against the previous release, is not done yet. There is
nothing to extend, and building a second comparison tool here would duplicate TASK-367.

Extend the check of TASK-367 so that it also covers the API tier of every runtime artifact checked by the
`api-boundary` module (`prefab-core`, `prefab-test`, persistence, streams, security, OpenAPI, AsyncAPI, Avro):
fail the build on a binary-incompatible change to a type resolved as API, with the same documented way to
acknowledge an intended break. Generated-code support, incubating and internal types are excluded.

Resolve the tier with the rule documented in the extension point guide (type marker, enclosing type, package marker,
`internal` package) so the check and `api-boundary` agree. Package markers are not visible to class-level filters in
every tool, so decide whether the comparison reads the markers from bytecode or from a generated include list.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The build compares the API tier of every runtime artifact checked by `api-boundary` with the previous release and fails on a binary-incompatible change
- [x] #2 Generated-code support, incubating and internal types never fail the check
- [x] #3 An intended break can be acknowledged the same way as for the plugin API (TASK-367) and is listed in the changelog with its upgrade recipe
- [x] #4 The extension point guide's "Compatibility tiers" section drops the sentence that says the check is pending
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
TASK-367 added the check: `japicmp-maven-plugin` is configured in the parent `pom.xml` `pluginManagement` (includes
`@PrefabApi`, excludes `@PrefabInternal`, fails on binary-incompatible changes, compares with the newest earlier release)
and a module opts in by declaring the plugin; intended breaks are `<exclude>` entries in that module
(`combine.children="append"`), documented in the extension point guide §8.13. Annotation filters see type and member
annotations, not `package-info`, so runtime artifacts whose API is marked per package need per-type markers or an explicit
include list here. The release baseline must carry the markers for the comparison to bite (the first release with TASK-454
markers is the first useful baseline).
<!-- SECTION:NOTES:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
**Analysis (2026-12-04).** TASK-367 is merged: the parent pom manages `japicmp-maven-plugin` with the annotation filters
`include @PrefabApi` / `exclude @PrefabInternal`, and only `prefab-annotation-processor` opts in.

japicmp 0.28.0 cannot apply those annotation filters to the runtime artifacts with the documented tier rule:

- `AnnotationClassFilter` looks at the class and its direct declaring class only.
- When an annotation filter is configured, `JarArchiveComparator.updatePackageFilter` reads every `package-info` and
  turns a marked package into a **non-exclusive** package filter, so it also covers subpackages; and excludes always win
  over includes. With the runtime markers that would exclude `be.appify.prefab.test.asserts` (API) because
  `be.appify.prefab.test` is internal, and `PrefabPage`, `EnablePrefab`, `SerializationFormat`, `EventRegistry` and
  the other type-marked API types in internal packages, because the type marker no longer wins.

**Decision: an explicit, name-based include list per module, verified against the bytecode.** Each runtime module with
API types opts into the check and lists its API tier by name in its `japicmp-maven-plugin` configuration: exact
package includes (`includeExclusively`, so a package marker does not cover subpackages) for `@PrefabApi` packages,
class includes for `@PrefabApi` types elsewhere, class excludes for non-API types in an API package. No annotation
filter, so japicmp's `package-info` handling never kicks in. An `api-boundary` test runs japicmp's own `Filters` over
the compiled classes of each artifact and fails when the configured filter selects a type that is not API, misses an
API type, or when a module with API types is not compared (or a module without one is, since an empty include list
compares everything). Acknowledging a break stays the same as for the plugin API: an `<exclude>` in the module's
japicmp configuration plus the changelog entry.

The annotation filters move from the parent into `annotation-processor/pom.xml`; the parent keeps the shared
mechanics, so a new module never inherits the package-info semantics by accident.

Baseline: 0.13.2 carries no markers, but the name-based filter compares it anyway, so the [Unreleased] breaks of the
API tier are acknowledged by excludes that name the changelog entry.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- **Check.** `prefab-core`, `prefab-test`, `prefab-streams`, `prefab-streams-engine`, `prefab-streams-kafka`,
  `prefab-security` and `prefab-avro` (every runtime artifact with API types) declare `japicmp-maven-plugin` with a
  name-based filter of their API tier. The other runtime artifacts have no API types and are not compared: a filter
  without includes would compare everything. The parent keeps only the shared mechanics plus `includeExclusively`;
  the annotation filters moved into `annotation-processor/pom.xml`.
- **Agreement with the tier rule.** `RuntimeApiCompatibilityTest` (api-boundary) evaluates each module's filter with
  japicmp's own `Filters` (test dependency `japicmp`) over the compiled classes and fails when it compares a non-API
  type (AC #2), misses an API type (AC #1), compares a member marked `@PrefabInternal`, uses an annotation filter, or
  when the set of compared artifacts differs from the set with API types. A type an exclude names exactly counts as an
  acknowledged break. `CompatibilityRulesTest` proves each rule can fail with the boundary fixtures.
- **Processor gap found and closed.** japicmp's annotation filter only looks at the type and its directly enclosing
  type, so `Operation.ViewCommand.CommandKind`, `Operation.Streaming.StreamMode` and `Operation.ViewQuery.ViewMode`
  were API but not compared by TASK-367's check. They now carry `@PrefabApi`, and
  `PluginApiBoundaryTest.pluginApiTypesAreMarkedWhereTheCompatibilityCheckSeesThem` keeps it that way.
- **Baseline 0.13.2.** The name-based filter compares the previous release even though it has no markers. It reported
  the moved `core.annotations.rest` annotations (already in the changelog) and two breaks the changelog did not list:
  the Avro / `Event.Serialization` methods removed from `EventRegistry` (TASK-408, #309; `Not automated`) and
  `StreamBackend` turning from an enum into a record (TASK-338; new declarative recipe
  `be.appify.prefab.rewrite.MigrateStreamBackend`, part of `UpgradePrefab`). All three are acknowledged in the
  `excludes` of `core/pom.xml` and `streams/pom.xml`, to be removed once the next release is the baseline (AC #3).
- **Docs.** Extension point guide §8.13 drops the "pending" sentence (AC #4) and describes both filter styles;
  `upgrading.md`, `CHANGELOG.md`, decision-009 and decision-020 are updated.
- **Verified.** `mvn -pl api-boundary,rewrite -am verify` with the boundary and recipe tests: all eight japicmp
  comparisons pass with the acknowledgements, and fail without them (first run, on the `core.annotations.rest` moves).
- No cheat sheet, recipe, benchmark or agent context change: the check is a build guard and does not change what an
  application declares or what is generated.
<!-- SECTION:NOTES:END -->
