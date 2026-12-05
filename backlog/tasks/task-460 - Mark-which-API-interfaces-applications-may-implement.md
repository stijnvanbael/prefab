---
id: TASK-460
title: Mark which API interfaces applications may implement
status: To Do
assignee: []
created_date: '2026-12-05 12:00'
labels:
  - api
  - architecture
milestone: m-11
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API audit of 2026-12-05 (decision-020).

`@PrefabApi` does not say whether an interface is meant to be implemented by applications or only called. Of the 35 API
interfaces, some are SPIs applications implement (`TenantContextProvider`, `AuditContextProvider`, `Migration`,
`EventRegistryCustomizer`, `SerializationFormat`, `StreamProcessor`, `PrefabPlugin`, `FrontendPlugin`,
`HttpSecurityCustomizer`, ...) and others are implemented only by Prefab and called by applications (`PrefabStream`,
`PrefabGroupedStream`, `Store`, `ReadableStore`, `GlobalStore`, `StreamProcessorContext`, `PrefabStreams`,
`TopologyTestHarness`, `TopologyInput`, `TopologyOutput`, `TopologySession`, ...).

Without the distinction, any method added to a call-only interface in a minor release breaks an application that
implemented it (a test double, a decorator). japicmp does not catch this: adding an abstract method to an interface is
binary compatible. The classification has to exist when 1.0 ships; it cannot be applied retroactively.

Introduce a marker (for example `@PrefabApi(implementable = false)` or a separate annotation), classify every API
interface and abstract class, document the rule (call-only types may gain abstract methods in a minor release;
implementable types gain only `default` methods), and check in `api-boundary` that every API interface is classified.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Every API interface and abstract API class is classified as implementable or call-only
- [ ] #2 The versioning policy and the extension point guide state what a minor release may add to each kind
- [ ] #3 An `api-boundary` test fails for an unclassified API interface
- [ ] #4 Generated agent guidance does not suggest implementing a call-only interface
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
