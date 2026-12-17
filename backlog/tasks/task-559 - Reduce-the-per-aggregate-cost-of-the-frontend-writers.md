---
id: TASK-559
title: Reduce the per-aggregate cost of the frontend writers
status: To Do
assignee: []
created_date: '2026-12-17 10:00'
labels:
  - performance
  - annotation-processor
milestone: m-14
dependencies:
  - TASK-496
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found with the timings report of TASK-496 (`backlog/docs/processor-timings.md`). On the 200-aggregate synthetic
model the `frontends` phase is the largest phase of the processor: 3.2 s of 9.4 s, of which `RestFrontendPlugin` takes
1.56 s and `ThymeleafFrontendPlugin` 1.50 s, about 7.5 ms per aggregate for each. Together with the aggregate writers
(1.8 s) and the additional files of the test-support plugins (2.0 s), code generation per aggregate is where the
processor spends its time, so a saving per generated type multiplies by the size of the model.

Profile `writeFrontend` of both plugins and look for repeated work per aggregate or per operation (type resolution,
repeated `TypeManifest` or `Elements` lookups, JavaPoet specs rebuilt for every operation, request-record building
that several operations share). Keep the generated code identical.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The profile names the three most expensive steps of `writeFrontend` for each of the two plugins
- [ ] #2 The `frontends` phase of the 200-aggregate synthetic model is measurably below the 3.2 s baseline, and the generated sources are byte-for-byte unchanged
- [ ] #3 The new numbers replace the baseline in `backlog/docs/processor-timings.md`
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
