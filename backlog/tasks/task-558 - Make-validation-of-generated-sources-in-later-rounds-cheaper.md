---
id: TASK-558
title: Make validation of generated sources in later rounds cheaper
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
Found with the timings report of TASK-496 (`backlog/docs/processor-timings.md`). On the synthetic model, the
`validation` phase of round 2 (the round that sees the sources Prefab generated in round 1) takes 15 ms at 8
aggregates, 93 ms at 100 and 244 ms at 200: it more than doubles when the model doubles, while the same phase in
round 1 grows from 76 ms to 113 ms. Round 2 only has generated types as root elements, so the validators
(`EventBindings`, `StreamStateFormats`, `ServiceKeyValidator`, `CreateOrUpdateValidator`, `RestEndpointValidator`, the
`validateModel` checks) walk about 2,600 types that carry nothing the user wrote.

Find out which validator scales worst (profile with the report on and a sampling profiler) and skip, or index, the
work for types that the processor generated itself in the previous round, without hiding a diagnostic about
hand-written code.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The `validation` phase of round 2 of the 200-aggregate synthetic model is at most linear in the model size and clearly below the 244 ms baseline
- [ ] #2 Diagnostics about hand-written code are unchanged (existing validator tests pass)
- [ ] #3 The new numbers replace the baseline in `backlog/docs/processor-timings.md`
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
