---
id: TASK-506
title: Share Schema Registry settings with external Avro serdes
status: Done
assignee: []
created_date: '2026-12-07 14:36'
labels:
  - avro
  - test
  - interoperability
dependencies: []
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
External Confluent serdes cannot interpret Prefab's mock-registry flag. In-memory messaging currently removes
configured registry URLs, while AvroFormat privately supplies its own mock URL. Expose a supported, non-mutating
resolver and make in-memory setup safe for all Kafka client scopes, including external Streams serde beans.

## Analysis

- Extend `SchemaRegistrySupport` in `prefab-avro` with public map-based `resolve` overloads. Scoped client settings
  override common settings; explicit mock opt-in in either input wins over every URL and scoped false flags.
- Use the existing `mock://schema-url` scope so Prefab and Confluent exchange schema IDs. Preserve unrelated options
  and fail fast when neither a nonblank URL nor mock opt-in is present.
- Delegate AvroFormat policy to the resolver while retaining topic-aware diagnostics and JSON-only behavior.
- Apply in-memory Kafka settings after KafkaProperties initialization, not during serializer creation. Normalize
  shared, producer, consumer and streams maps to the canonical mock URL and flag; external serde bean creation order
  must not permit real registry access. The resolver itself never mutates either input.
- Mark the support class as stable API and add it to the artifact's compatibility filter.
- No broker, registry service, or container is needed. Use a real GenericAvroSerde with Confluent's mock registry.
- Consumer handoff: `be.appify.prefab:prefab-avro:1.0.0-SNAPSHOT`, Confluent `kafka-streams-avro-serde:8.4.1`
  (the existing managed dependency), `SchemaRegistrySupport.resolve(common, scoped)`. No Fluvius agent is visible
  in the current session, so direct coordination remains unavailable; publish the contract and version in the PR.
- No generated artifacts change. Update configuration, module/extension guidance, cheat sheet, testing recipe and
  an Avro benchmark task. This adds an API and strengthens explicit test-only mock opt-in; no API is removed.

## Findings

- The MongoDB showcase's subject lookup treated every nonblank URL as HTTP. Both Avro integration tests
  reproduced `MalformedURLException` locally once in-memory mode exposed `mock://schema-url`. The lookup
  now uses the effective producer settings and Confluent's mock-aware client factory, preserving HTTP registry support.
- Resolver, bidirectional value/key interoperability and in-memory bean-order tests pass without infrastructure.
- Documentation bundle, recipe budget, benchmark catalog, API tier and binary compatibility filter checks pass.
- The new `avro-external-serde` benchmark's reference passes all 4 hidden tests; the unimplemented starter fails all 4
  as expected, using direct Windows Maven commands. The CLI cannot launch `mvn` on Windows; tracked as TASK-507.
- The full application-facing material check hits the known Windows generated-source filtering failure (TASK-458).
  Its benchmark and documentation-specific checks pass. Do not modify unrelated generated files to mask that failure.
- Consumer coordination requires a rebuilt `prefab-avro:1.0.0-SNAPSHOT` containing this API, not merely an older artifact
  with the same snapshot version. Confluent remains at 8.4.1; no dependency changes are necessary.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A documented stable resolver preserves unrelated properties and does not mutate its inputs.
- [x] #2 Explicit configuration works outside mock mode; missing configuration fails with actionable diagnostics.
- [x] #3 In-memory mode overrides real and alternate mock URLs in every scope, regardless of serde bean order.
- [x] #4 Prefab and GenericAvroSerde serialize and deserialize in both directions using identical schema IDs.
- [x] #5 Focused infrastructure-free tests cover common/scoped precedence, mock flags, missing configuration and existing Prefab behavior.
- [x] #6 Consumer documentation, recipe, cheat sheet, benchmark and API compatibility declarations are aligned.
- [x] #7 API and dependency versions are supplied for the Fluvius integration handoff.
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Added stable `SchemaRegistrySupport.resolve(Map<String, ?>)` and `resolve(common, scoped)` overloads in `prefab-avro`,
with a compatibility-filter entry. AvroFormat delegates to this policy, retaining JSON-only behavior and topic-aware
startup errors. In-memory messaging now normalizes all four Kafka property scopes using a static BeanPostProcessor,
after binding and before dependent beans initialize; the Avro runtime remains optional in that auto-configuration.

Verification: 52 focused Avro/resolver/in-memory messaging tests pass. RecipeDocumentationTest, WorkspaceFactoryTest,
TaskCatalogTest, AgentGuidanceBundleTest, ApiBoundaryTest and RuntimeApiCompatibilityTest pass. The benchmark reference
passes 4 tests and its starter fails as expected. No broker, registry service, container or helper image was started.
Container-dependent suites were not selected under the local image policy.

Known unrelated verification limitations: TASK-458 excludes generated example files incorrectly on Windows;
TASK-507 tracks benchmark Maven process launching. Maven compiles the test module with annotation processing disabled
as configured by its POM; IntelliJ's per-file test build instead attempts processing these multi-platform fixtures.
The IDE runtime-only build passes. No unrelated configuration or generated sources were changed.

Renumbered from TASK-489 to TASK-506 after rebasing onto the concurrently added 1.1 milestone tasks (489-505);
the Windows benchmark follow-up similarly moved from TASK-490 to TASK-507.

Fluvius/DCS handoff: consume a newly built `be.appify.prefab:prefab-avro:1.0.0-SNAPSHOT` containing `resolve`, aligned
with Confluent `kafka-streams-avro-serde:8.4.1`. Configure external serdes with
`SchemaRegistrySupport.resolve(kafka.getProperties(), kafka.buildStreamsProperties())`. Do not configure
`mock://mocked` independently. Direct Fluvius-agent acknowledgement is unavailable in this session.
<!-- SECTION:NOTES:END -->
