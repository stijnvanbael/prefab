---
id: TASK-505
title: Generate observations when Micrometer is on the compile classpath
status: To Do
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - observability
  - configuration
  - annotation-processor
milestone: m-14
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Generated services and event consumers get Micrometer observations only with the compiler option
`-Aprefab.observations.enabled=true` (default `false`). Most Spring Boot applications have
`micrometer-observation` through Actuator, and an observation with no registry configured costs next to nothing, so the
opt-in mostly means applications miss operation metrics and traces they would have wanted.

Evaluate defaulting the option to "on when `io.micrometer.observation.ObservationRegistry` is on the compile
classpath", still overridable with `=false`. Weigh the compatibility impact (new metrics and spans appear after an
upgrade; check tag cardinality) against the benefit, and decide whether this is a 1.x default or waits for 2.0.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The decision (default on when Micrometer is present, or stay opt-in) is recorded with its compatibility reasoning
- [ ] #2 If adopted: observations are generated without the option when Micrometer is on the compile classpath, `=false` turns them off, and the configuration reference and changelog say so
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
