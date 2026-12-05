---
id: TASK-461
title: Complete the 1.x compatibility policy
status: Done
assignee: []
created_date: '2026-12-05 12:00'
labels:
  - documentation
  - api
  - release
milestone: m-11
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API audit of 2026-12-05 (decision-020).

The versioning policy in `CHANGELOG.md` covers "annotations, generated artefacts, extension points, or behavior" but
leaves out contracts that applications rely on and that cannot be clarified after 1.0 without surprising someone:

- **Records** in the API (`Binary`, `Reference`, `ViewContext`, `PrefabPage`, `AuditInfo`, the operation model records
  of the plugin API, ...): may a minor release add a component (keeping the previous constructor)? Record patterns
  that deconstruct a Prefab record are then not covered.
- **Enums** (`Exposure`, `PublishTo`, `Compatibility`, `ResultKind`, `ParameterRole`, `FrontendPolicy`, ...): a minor
  release may add constants, so exhaustive `switch`es over them are not covered.
- **Platform baseline**: the Java version, Spring Boot major, Jackson major (`JsonFormat(JsonMapper)`,
  `SerializationFormat.decodeTree`) and Spring Data (`PrefabPage implements Page`) that 1.x stays on, and whether a
  minor release may raise them.
- **Wire and storage contracts**: message header names (`prefab-event-type`, `prefab-event-version`,
  `prefab-content-type`, `prefab-message-id`, ...), event type identity on the wire (the Java class name: Kafka
  `__TypeId__`, Pub/Sub `type` attribute, SNS/SQS), the polymorphic discriminator (simple class name in the `type`
  column and JSON property), stream state encoding, generated table, column and index naming, and the guarantee that an
  unchanged model generates no new migration after a minor upgrade.
- **Build tooling and configuration**: the `prefab-maven-plugin` goal `install-agent-guidance` and its `prefab.agent.*`
  properties, the recipe name `be.appify.prefab.rewrite.UpgradePrefab`, annotation processor options (`-Aprefab.*`) and
  configuration properties (`prefab.*`). Neither `maven-plugin` nor `rewrite` has tier markers or a compatibility check.

Write the policy, link it from `extension-points.md` and `upgrading.md`, and add the build tooling names to an existing
contract test if one fits.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The versioning policy states the rules for records, enums, the platform baseline, wire and storage contracts, and build tooling
- [x] #2 The maven plugin goal and properties and the `UpgradePrefab` recipe name are documented as stable and covered by a test
- [x] #3 Developer guide and extension point guide link to the policy
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
The policy lives in `backlog/docs/compatibility.md` (records, enums, platform baseline, wire and storage contracts,
build tooling, and which check covers what). `CHANGELOG.md` summarises each rule under "Versioning policy" and links
it; `developer-guide.md`, `extension-points.md` §8.13 and `upgrading.md` link to it. The page ships with
`prefab-maven-plugin` (added to the guidance includes).

Baseline facts taken from the build: `maven.compiler.release` 21, Spring Boot 4.x parent, Jackson 3 (`tools.jackson`),
`PrefabPage implements Page`.

Tests: `BuildToolingContractTest` (maven-plugin) pins the goal, the `prefab.agent.directory` and `prefab.agent.targets`
properties and the default targets from the generated plugin descriptor. The `UpgradePrefab` recipe name was already
loaded by `UpgradePrefabRecipeTest`; the constant is now documented as stable. `prefab.*` properties are covered by
`ConfigurationReferenceTest`.

No public behaviour changed, so no cheat sheet, recipe or benchmark change is needed. The record, enum, platform and
no-new-migration promises are not machine-checked; see the follow-up task.
<!-- SECTION:NOTES:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
