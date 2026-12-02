---
id: TASK-454
title: Mark API, generated-code support and internal types in published artifacts
status: Done
assignee: []
created_date: '2026-12-01 12:00'
updated_date: '2026-12-02 10:00'
labels:
  - api
  - architecture
  - documentation
  - api-boundary
milestone: m-11
dependencies:
  - TASK-367
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Implements decision-020 for the runtime artifacts. TASK-367 does the same for the processor plugin API; reuse its
markers and compatibility check.

Every type in `prefab-core` is public today, and `core.spring`, `core.util`, `core.domain` and `core.kafka` mix
application-facing types (`EventPublisher`, `EventType`, `Keyed`, `Binary`, `Reference`, `AuditContextProvider`,
`TenantContextProvider`, `Migration`, `SerializationFormat`, `problem.*`, `@EnablePrefab`, the `*Customizer`
interfaces) with types only generated code calls (`IdentifierShortener`, `TsVectorExpression`, `InitialsExpression`,
`FullTextLanguages`, `SortRestrictions`, `SubscriptionRequest`, `StreamPublisher`, ...) and plain implementation.
A first inventory exists in the scan behind decision-020; verify each type's callers before assigning a tier.

Introduce the tier markers in `prefab-core`, apply them to `prefab-core`, `prefab-test`, the persistence, messaging,
streams, security, OpenAPI, AsyncAPI and Thymeleaf runtime artifacts, and move internal types into `...internal`
packages where that is cheap.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Tier markers exist, are documented in the extension-point guide and `CONTRIBUTING.md`, and every public type of a published runtime artifact has a tier (by package or by type)
- [x] #2 An ArchUnit test fails when an API-tier signature exposes an internal type, and when an application-facing example depends on a non-API type
- [x] #3 The Javadoc of each published artifact shows the tier, and the agent cheat sheet, recipes and generated agent context reference API-tier types only
- [x] #4 The binary-compatibility check from TASK-367 also covers the API tier of runtime artifacts, or a follow-up task records why not (TASK-367 is not done yet, so the check does not exist; follow-up TASK-456)
- [x] #5 The incubating marker is applied to the Thymeleaf frontend (`prefab-thymeleaf` and its processor plugin), and its docs, cheat sheet entry and recipe state that it is incubating
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Markers.** `be.appify.prefab.core.api` in `prefab-core`: `@PrefabApi`, `@GeneratedCodeSupport`, `@Incubating`,
`@PrefabInternal` (all `@Documented`, runtime retention, target type and package). TASK-367 had not delivered markers
yet, so they are introduced here; TASK-367 reuses them. `@PrefabInternal` exists next to "unmarked is internal" so
that an internal choice is explicit and a forgotten package is distinguishable from an internal one (the test fails
on the latter). Resolution: type marker, enclosing type, package marker, `internal` package.

**Application.** Every package of `prefab-core`, `prefab-test`, `prefab-postgres`, `prefab-mongodb`,
`prefab-security`, `prefab-openapi`, `prefab-async-api`, `prefab-thymeleaf` (both packages, incubating),
`prefab-streams`, `prefab-streams-engine`, `prefab-avro` and the four `prefab-streams-*` backends has a
`package-info.java` marker; mixed packages carry per-type markers. Tiers were assigned from the callers of each type:
generated code (processor sources, `ClassName.get` strings), the example applications and the benchmark tasks. The
processor-side artifacts (`annotation-processor`, `avro-processor`, `kafka`, `pubsub`, `sns-sqs`) are TASK-367's.
`prefab-security` gets `prefab-core` as a `provided` dependency, only to compile against the markers (it had `test`
scope; nothing changes on an application's runtime classpath).

**Findings of the scan that shaped tiers.**
- Generated-code support types that expose other types (`SqsSubscriptionRequest` exposes `SqsMessageMetadata`,
  `SqsMessageConsumer`, `SqsSubscription`) pull those in as generated-code support.
- `InMemoryEventBus` (used in application tests) exposes `DomainEventDispatcher`, `MessageCodec`, `HandlerFailure`;
  `CapturingDomainEventPublisher` extends `DomainEventPublisher`; `InMemoryTopologyTestHarness` returns
  `InMemoryTopologySession`. All of these are therefore API now. Revisit with TASK-447/448 when messaging moves.
- `CustomerRegisteredMigrationTest` in the showcase used `EventMigrator`, `EventVersions` and `MessageVersions`
  (internal machinery, covered by `GenericEventMigrationTest` in core). The two tests that used them were removed; the
  tests of the application's own `Migration` stay. `SerializationFormats` became API because the Avro benchmark
  acceptance test injects it.
- Types still in the wrong place (messaging runtime in `core.kafka`/`core.pubsub`/`core.sns`, REST annotations in
  `core.annotations.rest`) are marked where they are. TASK-447, TASK-448 and TASK-449 must carry their package marker
  (`package-info.java`) along when they move; the `api-boundary` test fails on a new unmarked package.
- No type was moved to an `internal` package. Moves change class names that auto-configuration imports, test
  fixtures and Spring factories reference, and the large moves are TASK-447/448/449 anyway; marking is the cheap, safe
  step. New internal code should go into `internal` packages (documented in CONTRIBUTING.md).

**Enforcement.** New unpublished module `api-boundary` (`prefab-api-boundary`, ArchUnit 1.5.1, deploy skipped) imports
the runtime artifacts from the classpath. `ApiBoundaryTest`: every public type has a tier, Thymeleaf is incubating,
and no API/incubating signature (public or protected field, method, constructor, throws, supertype) exposes a type of a
tier its callers may not use (generated-code support may expose API and generated-code support). `BoundaryRulesTest`
proves with fixtures that these rules and the reference scan fail. `ApplicationFacingMaterialTest` scans the example
applications, benchmark task sources, recipes, cheat sheet and the agent-context renderer: they may refer to API and
incubating types only. The application-facing check works on source imports, not on compiled examples, because the
examples compile from several source roots and variants. Unresolvable names are ignored (the compiler checks code). Java examples linked from recipes are scanned too. The signature rule also inspects generic supertypes and type-parameter bounds.

**CI.** `api-boundary` depends on every runtime artifact, so the CI planner selects it whenever one changes; a docs or example change runs `ApplicationFacingMaterialTest` through a new CI step. The planner has a `boundary` output so benchmark-only changes (which suppress the documentation checks) also run it; planner tests cover docs, example, benchmark and runtime changes. The release manifest test skips the module like `benchmark` (unpublished).

**Docs.** Extension point guide 8.13 "Compatibility tiers", CONTRIBUTING "Marking the API boundary", modules guide,
feature guide 7.22, cheat sheet (Thymeleaf entry and a "Do not"), the five Thymeleaf recipes (incubating line,
`thymeleaf-screens` is at the 3,000 character budget), CHANGELOG. No benchmark task: the markers are metadata and change
no application behaviour. Javadoc shows the markers on package and type pages (checked for `prefab-core`).

**Not done.** AC #4: the binary-compatibility check does not exist (TASK-367 open). TASK-456 extends it to the API tier
once it does. Until then the extension point guide says so.
<!-- SECTION:NOTES:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
