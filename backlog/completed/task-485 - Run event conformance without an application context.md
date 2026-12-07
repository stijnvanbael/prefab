---
id: TASK-485
title: Run event conformance without an application context
status: Done
assignee: []
created_date: '2026-12-07 10:52'
labels:
  - testing
  - events
dependencies:
  - TASK-383
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Generated event conformance tests require a Spring Boot application and a platform-specific message codec. An
event-only module can depend on `prefab-avro` without either, so its generated tests fail before testing the events.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 An event-only Avro module runs generated serialization conformance tests without a Spring Boot application or a messaging platform.
- [x] #2 Application modules retain their existing checks of the actual in-memory platform codec and application wiring.
- [x] #3 Cover ordinary, nested, sealed and generic events, and keep opt-outs effective.
- [x] #4 Document the distinction between standalone format checks and application wiring checks.
<!-- AC:END -->

## Implementation Plan
<!-- SECTION:PLAN:BEGIN -->
The existing tests intentionally check application wiring, so replacing their codec with a synthetic one would hide
application configuration failures. Select those tests only when Spring Boot would find an application configuration,
and generate separate standalone format checks for modules without one. A standalone check exercises the format and
generated converters, but cannot claim to verify a broker's framing or application wiring. Format plugins contribute
their own fixture construction; the Avro fixture assembles only the generated schema and converter dependencies.
Unknown formats must report the absence of standalone support rather than silently passing.

Verify the generated tests in a Maven-style event-only project with no broker, as well as a real application context.
Keep the existing per-event and module-wide opt-outs, and update generated agent guidance and benchmark coverage.
<!-- SECTION:PLAN:END -->

## Implementation Notes
<!-- SECTION:NOTES:BEGIN -->
- Generated application tests use Spring Boot's package-based configuration discovery and retain the actual in-memory
  messaging codec. Missing or non-matching codecs fail explicitly, and ambiguous application configurations remain
  errors. A complementary condition runs standalone JSON or Avro format checks when no application is discoverable.
- Standalone Avro checks assemble generated schemas, converters and reader-schema registrars without starting a Spring
  application context. Formats without a fixture, or that require transport metadata, are explicitly disabled with a
  reason. Bare Avro sealed values are read as their concrete payloads rather than using transport type metadata. The
  generated tests' runtime helpers are marked as generated-code support.
- The event-only Maven fixture covers JSON, ordinary and nested Avro, sealed events, generic bindings, mixed-format
  bindings and schema-first events. Generic Mother factories use their binding suffix, and format selection follows the
  matching concrete binding. The originating `@Avsc` contract's opt-out survives generated annotations and incremental
  recompilation; per-event and module-wide opt-outs are also covered.
- The in-memory showcase's JSON, sealed-event and schema-first Avro checks continue through the real Kafka codec.
  Reference documentation, agent guidance, the testing recipe and the Avro benchmark describe and exercise both modes.
- CI selects the new fixture when the Avro runtime or processors change, and the release-manifest guard respects its
  explicit deployment opt-out. The fixture also disables Central publishing.
- Focused Maven and documentation/guidance checks passed without starting containers. The benchmark's standalone hidden
  acceptance test also passed; its full container-dependent acceptance test was not run under the local image policy.
- API and plugin boundary checks passed. The application-facing examples scan still fails on Windows because it includes
  generated `target` paths; that existing portability issue is tracked by TASK-458.
<!-- SECTION:NOTES:END -->
