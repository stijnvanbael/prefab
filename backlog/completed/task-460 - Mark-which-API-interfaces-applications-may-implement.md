---
id: TASK-460
title: Mark which API interfaces applications may implement
status: Done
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
- [x] #1 Every API interface and abstract API class is classified as implementable or call-only
- [x] #2 The versioning policy and the extension point guide state what a minor release may add to each kind
- [x] #3 An `api-boundary` test fails for an unclassified API interface
- [x] #4 Generated agent guidance does not suggest implementing a call-only interface
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- Two marker annotations in `be.appify.prefab.core.api` instead of an attribute on `@PrefabApi`: `@Implementable` and
  `@CallOnly`. `@PrefabApi` is mostly applied per package, so a boolean attribute could not tell "classified as
  call-only" from "not classified"; two markers make a missing classification detectable.
- Classified 48 API interfaces and abstract classes: `@Implementable` for SPIs, customizers, callbacks, marker
  interfaces (`Key`, `Keyed`, `ViewCommands`), `StreamProcessor` and its base classes, the in-memory bus listener and
  the processor `PrefabPlugin` and `FrontendPlugin`; `@CallOnly` for stores, streams, topology test types, upload
  and assertion steps, `MessageCodec`, `HttpMethod` (constants only), the sealed `SerializationFormat.Target` and
  `Operation`, and `DataType`. Where an application could plausibly write a test double of a type that Prefab otherwise
  implements, the type is still `@CallOnly`: that is the point of the marker.
- `BoundaryRules.unclassifiedExtensionTypes` fails for an API interface or abstract class (annotations, enums and records
  excluded) with none or both markers; `misplacedClassifications` fails for a marker anywhere else. Both run over the
  runtime artifacts (`ApiBoundaryTest`) and the processor (`PluginApiBoundaryTest`), and `BoundaryRulesTest` proves they
  can fail with fixtures.
- Documented in the versioning policy (`CHANGELOG.md`), `extension-points.md` section 8.13, `CONTRIBUTING.md` and the
  agent cheat sheet ("Do not implement a `@CallOnly` type"). The cheat sheet is the only generated agent guidance that
  lists "do not" rules; no recipe suggests implementing a call-only type.
- No benchmark task and no upgrade recipe: the change adds markers only and breaks no contract; a benchmark cannot
  meaningfully exercise a negative rule that is enforced at review time. japicmp ignores added annotations.
<!-- SECTION:NOTES:END -->
