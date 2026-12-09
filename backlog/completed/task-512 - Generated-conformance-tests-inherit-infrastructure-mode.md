---
id: TASK-512
title: Generated conformance tests inherit infrastructure mode
status: Done
assignee: []
created_date: '2026-12-08 12:40'
labels:
  - testing
  - configuration
  - bug
dependencies: []
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Generated event and REST security conformance tests add `prefab.test.containers=false`, overriding the application's
configured infrastructure mode. Remove those generated overrides so the shared setting selects in-memory or real
container infrastructure, provide the active platform codec in either mode, and ensure the Kafka container network is
available when containers are enabled.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Generated conformance tests inherit `prefab.test.containers`: absent and false select in-memory; true selects containers.
- [x] #2 Generated annotations do not override the setting; explicit handwritten per-test overrides retain their documented precedence.
- [x] #3 Kafka network auto-configuration is available in container mode without requiring a Docker-backed regression test.
- [x] #4 Reference, recipe, and agent guidance document the shared mode and precedence.
- [x] #5 Focused regression tests pass without starting disallowed Testcontainers images.
<!-- AC:END -->

## Implementation Plan
<!-- SECTION:PLAN:BEGIN -->
Remove forced TestPropertySource annotations from both generators. Supply platform MessageCodec beans from their active
serializers independently of the in-memory bus, and condition the Kafka network/container auto-configuration on the
shared mode property. Exercise generated source with absent/false/true modes using a mock Kafka container; update
documentation and verify focused processor, test infrastructure, REST, and generated-code checks without Docker.
<!-- SECTION:PLAN:END -->

## Implementation Notes
<!-- SECTION:NOTES:BEGIN -->
- Removed the forced in-memory `@TestPropertySource` from generated event and REST security tests. Added a generated-source
  regression that compiles a Kafka event and runs its generated round-trip with the property absent, false, and true;
  mode assertions verify that the generated annotation does not force either backend.
- Moved platform codec beans out of in-memory-only auto-configuration so generated event checks can use production
  platform serializers in container mode, without starting a broker.
- Registered Kafka container/network configuration only when `prefab.test.containers=true`; the regression supplies a
  mocked Kafka container and verifies the network bean appears only in container mode. Added explicit test-property
  precedence coverage.
- Updated configuration, generated-artefact, feature-guide, recipe and agent guidance. The Avro/Kafka benchmark now
  selects containers and requires application-backed generated conformance to inherit that mode; standalone receipt
  checks remain independent.
- Focused generated-mode, in-memory, processor, REST, agent-guidance and documentation-contract tests passed. The
  showcase example and its generated test sources compiled successfully with tests skipped. A broader showcase reactor
  test run surfaced a failure in `FrozenMigrationTest` and was stopped; container-backed tests were not run locally
  because the required image policy excludes their images.
<!-- SECTION:NOTES:END -->
