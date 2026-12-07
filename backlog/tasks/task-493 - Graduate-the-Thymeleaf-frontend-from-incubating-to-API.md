---
id: TASK-493
title: Graduate the Thymeleaf frontend from incubating to API
status: To Do
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - thymeleaf
  - api
  - release
milestone: m-14
dependencies:
  - TASK-489
  - TASK-490
  - TASK-492
  - TASK-422
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Decision-020 put the Thymeleaf frontend in the incubating tier for 1.0 so its shape could settle. Milestone m-14 aims to
ship it as a final, supported frontend in 1.1. This task is the switch, once the surface is tiered (TASK-489), the
template contract is pinned (TASK-490), the obvious operation gaps are closed (TASK-492) and the showcase proves it
(TASK-422).

Remove `@Incubating` from `prefab-thymeleaf`, `@ScreenField` and the processor plugin; record the change in an ADR
that amends decision-020 rule 8; enable the japicmp baseline; and remove the "Incubating" notes from modules.md, feature
guide 7.22, the annotation reference, the cheat sheet and the five Thymeleaf recipes. Mark milestone m-9 done or move its
remaining task (TASK-435) to a later milestone.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 No type of `prefab-thymeleaf` or `@ScreenField` is marked `@Incubating`, and the tier architecture test passes
- [ ] #2 An ADR records the graduation and amends decision-020
- [ ] #3 japicmp checks `prefab-thymeleaf` against its 1.1.0 baseline from the next release on
- [ ] #4 modules.md, feature guide 7.22, the annotation reference, the cheat sheet, the Thymeleaf recipes and the generated agent context no longer call the frontend incubating
- [ ] #5 The changelog announces the graduation
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
