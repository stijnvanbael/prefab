---
id: TASK-549
title: Make ProcessRunnerTest independent of runner load
status: To Do
assignee: []
created_date: '2026-12-11 16:10'
labels:
  - test
  - ci
  - bug
milestone: m-14
dependencies: []
references:
  - benchmark/src/test/java/be/appify/prefab/benchmark/ProcessRunnerTest.java
  - benchmark/src/main/java/be/appify/prefab/benchmark/ProcessRunner.java
priority: low
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`ProcessRunnerTest.recordsWhenEachOutputLineArrived` failed once in CI and passed on the re-run, on a pull request that
only changed CI configuration (`Verify tooling`, run 48809445598, `ProcessRunnerTest.java:31`):

```
Expecting actual: 195L to be greater than or equal to: 250L
```

The test runs `sh -c "echo first; sleep 0.3; echo second"` and asserts that the recorded arrival times of the two lines
are at least 250 ms apart. `ProcessRunner.copyLines` stamps a line with the time its reader thread *handled* it, not
the time the process wrote it. On a loaded runner the virtual thread that copies the output can start (or be
scheduled) late: the first line is then stamped late, while the second, written 300 ms after the first, is stamped on
time, and the gap shrinks below the bound. The timing is a property of the machine, so the assertion fails
intermittently without any defect in the code under test.

What the test is meant to prove is that arrival times are recorded per line and are in order, not that a runner meets a
millisecond budget.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The test no longer fails when the copier thread is delayed by up to a few hundred milliseconds
- [ ] #2 It still proves that a line is stamped when it arrives, not when the process ends (a regression that stamps both lines at the end must fail it)
- [ ] #3 Verified by running the test in a loop under CPU load (for example `stress` or several parallel test JVMs) without a failure
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Options, simplest first:

1. Keep the process, widen the margin: sleep 1 s and assert a gap of at least 500 ms. A delayed first stamp can then
   shrink the gap by at most the delay of the copier, which a loaded runner keeps well under 500 ms.
2. Make the test deterministic: let the process wait for a file that the test creates after it has seen the first
   line's arrival time, so the gap is decided by the test and not by `sleep`.

Prefer option 2 if it stays short; otherwise option 1. Do not delete the assertion on the gap: it is what distinguishes
per-line stamping from stamping at the end.
<!-- SECTION:PLAN:END -->
