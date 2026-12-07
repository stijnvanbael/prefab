---
id: TASK-496
title: Report where the annotation processor spends its time
status: To Do
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - performance
  - annotation-processor
  - developer-experience
milestone: m-14
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Compile time is Prefab's most visible cost for application developers and agents (every edit-compile-test loop pays it),
yet nothing measures it. TASK-168 removed bottlenecks found by reading the code; there is no timing to confirm what it
gained or to catch regressions, and no way for an application to tell whether a slow build is Prefab's fault.

Add a processor option (for example `-Aprefab.timings.enabled=true`, named per TASK-478) that reports, as a `NOTE`
diagnostic at the end of the compilation, the time per round, per phase (manifest building, validation, each plugin's
writers, file output and incremental-state bookkeeping) and the slowest aggregates. Keep the overhead negligible when the
option is off.

Then add a synthetic large model (for example 200 aggregates with references, child aggregates, filters, events,
views and every frontend), compile it in a dedicated, non-default build or a scheduled CI workflow, and record the
timings so regressions show up. Use the first report to decide which processor optimisations are worth tasks; record the
baseline in `backlog/docs/` (contributor documentation, not app-developer guidance).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A processor option prints per-round, per-phase and per-plugin timings and the slowest aggregates, and costs nothing measurable when off
- [ ] #2 A large synthetic model compiles in a dedicated build or scheduled workflow that records its timings
- [ ] #3 A baseline of the timings is recorded, and the slowest phases are turned into follow-up tasks or explained
- [ ] #4 The configuration reference documents the option
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
