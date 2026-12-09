---
id: TASK-514
title: Avoid repetitive Kafka and conformance test warnings
status: Done
assignee: []
created_date: '2026-12-09 09:40'
labels:
  - testing
  - kafka
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Enable Kafka Streams global processing exception handling by default ahead of Kafka Streams 5.0.
Select event conformance tests in the annotation processor instead of emitting mutually exclusive
JUnit classes and disabling one at runtime. Preserve the application's actual codec checks and
standalone format coverage.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Prefab's Kafka Streams configuration and topology harness default to global processing exception handling.
- [x] #2 Application events generate only platform wiring checks; standalone events generate only format checks.
- [x] #3 Verify both generation modes and preserve format and event opt-outs.
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- Kafka Streams opts in for both application wiring and the topology driver; Spring configuration can override the default.
- The processor selects one event test using compiler-visible Spring Boot configurations. Existing runtime conditions remain
  available to previously generated sources. A clean build removes stale classes after an upgrade or application change.
- Focused Maven checks passed for the processors, Kafka Streams, standalone Avro fixture, in-memory showcase, and
  agent guidance. Container-backed variants were not run locally.
- CI reproduced a missing generated application test in `GeneratedConformanceInfrastructureTest`: its compiler
  fixture supplied only an event, so the processor selected the standalone test. The fixture now supplies a
  Spring Boot configuration and checks that only the application test is generated.
<!-- SECTION:NOTES:END -->
