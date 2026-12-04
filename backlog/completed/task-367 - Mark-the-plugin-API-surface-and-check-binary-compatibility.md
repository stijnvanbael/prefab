---
id: TASK-367
title: Mark the PrefabPlugin API surface and check binary compatibility
status: Done
assignee: []
created_date: '2026-11-23 12:00'
updated_date: '2026-12-04 14:00'
labels:
  - annotation-processor
  - dx
milestone: m-11
dependencies:
  - TASK-051
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
decision-009 declares the `PrefabPlugin` hooks, `order()` / `EXECUTION_ORDER`, the member-conflict rule,
`PrefabContext` event discovery and the read accessors of the manifest types a provisional stable contract, and
everything else in the annotation processor internal. Nothing in the code tells plugin authors which is which, and
nothing stops a release from breaking a plugin by accident.

Make the boundary explicit and enforced, without moving packages in this story.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The plugin-facing types and members listed in decision-009 are marked as API (annotation or package documentation); public processor types outside that list are marked internal.
- [x] #2 The build compares the marked API against the previous release and fails on binary-incompatible changes, with a documented way to acknowledge an intended break.
- [ ] #3 An ArchUnit test keeps built-in plugins and external plugin modules (`kafka`, `pubsub`, `sns-sqs`, `avro-processor`; `terraform` was removed by TASK-444) from depending on internal processor types, or lists the remaining exceptions explicitly.
- [x] #4 The extension point guide states the compatibility promise, including that the javapoet major version is part of it, and decision-009 is updated from "provisional" to "stable".
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Note from the pre-1.0 API boundary scan: decision-020 (proposed) defines API, generated-code support, internal and incubating tiers for all published artifacts. TASK-454 applies them to the runtime artifacts and should reuse the markers and compatibility check introduced here. Until this task is done, decision-020 treats the plugin API as incubating.

TASK-454 introduced the tier markers (`@PrefabApi`, `@GeneratedCodeSupport`, `@Incubating`, `@PrefabInternal` in `be.appify.prefab.core.api`) and the `api-boundary` ArchUnit module; reuse them for the plugin API. TASK-456 extends the compatibility check created here to the API tier of the runtime artifacts.

**Implementation (TASK-367)**

- Markers: the plugin API is marked per type with `@PrefabApi` (the root package of the processor mixes API and internal
  types and packages do not move in this story): `PrefabPlugin`, `PrefabContext`, the manifests incl. `AnnotationManifest`,
  `DataType`, `RequestParameterBuilder`, `ProcessingGuard`, `PrefabProcessingException`, the frontend contract
  (decision-016) and the operation model. Every other public processor type is `@PrefabInternal`, per type where a package is
  mixed (root, `frontend`, `operation`, `error`, `dbmigration`) and with a `package-info.java` elsewhere. The four plugin
  modules' public plugin classes are marked internal too.
- `@PrefabInternal` can now be put on a method, constructor or field: it carves a member out of an API type
  (`PrefabContext` keeps the event discovery, javac access, diagnostics, `guard()`, `frontends()` and
  `requestParameterBuilder()`; its constructors, `plugins()`, `configuration()`, `isPluginEnabledFor`, ... are internal).
  The `api-boundary` signature rule ignores internal members.
- Binary compatibility: japicmp (`japicmp-maven-plugin`, pinned in the parent's `pluginManagement`, opt-in per module)
  runs in `verify`, includes `@PrefabApi` types, excludes `@PrefabInternal` members, compares with the newest release
  before the project version (japicmp resolves the range itself when `<oldVersion>` is omitted) and fails on
  binary-incompatible changes only. An intended break is acknowledged with an `<exclude>` in the module's plugin
  configuration (`combine.children="append"` keeps the shared exclude); documented in the extension point guide §8.13.
  Verified by hand: with a baseline jar that has an extra API method the build fails with
  `PrefabPlugin.extraHook():METHOD_REMOVED`; the same method marked `@PrefabInternal` passes; an `exclude` acknowledges it.
- Known limit: the baseline 0.13.2 has no markers, so the comparison only starts to bite against the first release that
  carries them (annotation filters apply to both archives). Package-level markers are not visible to japicmp, hence the
  per-type markers on API types. TASK-456 reuses the pluginManagement entry for the runtime artifacts, which mark API
  mostly per package: it needs an include list or per-type markers.
- ArchUnit (`PluginApiBoundaryTest`, `PluginDependencyRules`): every public processor type has a tier, API signatures
  expose only API types, the decision-009 list is API, the promised `PrefabContext` members are not internal, and
  `kafka`, `pubsub`, `sns-sqs` and `avro-processor` depend on internal processor types only through an explicit exception
  list with a reason per entry (event platform support, serialization formats of decision-015, file output,
  `PrefabContext` members). A stale exception fails the test. `BoundaryRulesTest` has fixtures that prove the dependency rule
  can fail. The REST and Thymeleaf frontend modules are not in scope: REST is mid-extraction (TASK-412) and Thymeleaf is
  incubating (decision-020).
- Docs: extension point guide §8.13 ("The plugin API", compatibility promise incl. the JavaPoet major version, "Binary
  compatibility"), decision-009 now "stable" with the surface spelled out, decisions 015, 016 and 018 no longer say
  "provisional", changelog entry. Internal/contributor-facing change: no recipe, cheat sheet or benchmark change (no
  application-facing behaviour changed).
<!-- SECTION:NOTES:END -->
