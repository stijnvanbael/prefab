---
id: TASK-456
title: Check binary compatibility of the API tier of runtime artifacts
status: To Do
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
- [ ] #1 The build compares the API tier of every runtime artifact checked by `api-boundary` with the previous release and fails on a binary-incompatible change
- [ ] #2 Generated-code support, incubating and internal types never fail the check
- [ ] #3 An intended break can be acknowledged the same way as for the plugin API (TASK-367) and is listed in the changelog with its upgrade recipe
- [ ] #4 The extension point guide's "Compatibility tiers" section drops the sentence that says the check is pending
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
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
