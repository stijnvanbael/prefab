---
id: TASK-454
title: Mark API, generated-code support and internal types in published artifacts
status: To Do
assignee: []
created_date: '2026-12-01 12:00'
updated_date: '2026-12-02 09:00'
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
- [ ] #1 Tier markers exist, are documented in the extension-point guide and `CONTRIBUTING.md`, and every public type of a published runtime artifact has a tier (by package or by type)
- [ ] #2 An ArchUnit test fails when an API-tier signature exposes an internal type, and when an application-facing example depends on a non-API type
- [ ] #3 The Javadoc of each published artifact shows the tier, and the agent cheat sheet, recipes and generated agent context reference API-tier types only
- [ ] #4 The binary-compatibility check from TASK-367 also covers the API tier of runtime artifacts, or a follow-up task records why not
- [ ] #5 The incubating marker is applied to the Thymeleaf frontend (`prefab-thymeleaf` and its processor plugin), and its docs, cheat sheet entry and recipe state that it is incubating
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
