---
id: TASK-496
title: Report where the annotation processor spends its time
status: Done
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
- [x] #1 A processor option prints per-round, per-phase and per-plugin timings and the slowest aggregates, and costs nothing measurable when off
- [x] #2 A large synthetic model compiles in a dedicated build or scheduled workflow that records its timings
- [x] #3 A baseline of the timings is recorded, and the slowest phases are turned into follow-up tasks or explained
- [x] #4 The configuration reference documents the option
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `ProcessorTimings` (annotation-processor) is the recorder; `PrefabProcessor` creates it in `init` from `-Aprefab.timings.enabled` and prints the report as one `NOTE` when `processingOver()`. Off, it is the shared `OFF` instance: every call runs the action directly, no clock reading, no allocation. Phases nest and report exclusive time, so a round's phases add up to the round; plugin hooks (`hook(name, action)` around `runPlugin`) and aggregates are separate dimensions. `GeneratedFiles.buffered` takes the timings to measure the `file output` flush.
- Tests: `ProcessorTimingsTest` (fake clock for nesting, ordering, failure; real compilation for the note on and no note off).
- Synthetic model: new module `processor-timings` (`SyntheticModel` generator, `SyntheticModelTimingsTest`). The ordinary build compiles 8 aggregates so the generator stays correct; `-Dprefab.timings.aggregates=200` is the real run, scheduled weekly by `.github/workflows/processor-timings.yml` (job summary and artifact). The module is in the `processor` CI group and dependabot's list.
- Baseline (200 aggregates, 9.4 s in the processor of 24 s total): frontends 34 %, additional files 21 %, aggregate writers 19 %, file output 7 %; growth is sub-linear. Recorded in `backlog/docs/processor-timings.md`. Follow-ups: TASK-558 (round 2 validation is the one phase that grows faster than the model) and TASK-559 (frontend writers, the largest phase).
- Docs: `configuration.md` option row (checked by `ProcessorOptionsReferenceTest`), a troubleshooting entry, changelog. No cheat sheet or recipe: it is a diagnostic option, not an intent of building an application; no benchmark task for the same reason.
<!-- SECTION:NOTES:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
