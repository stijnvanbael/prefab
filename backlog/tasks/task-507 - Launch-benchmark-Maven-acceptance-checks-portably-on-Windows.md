---
id: TASK-507
title: Launch benchmark Maven acceptance checks portably on Windows
status: To Do
assignee: []
created_date: '2026-12-07 14:57'
labels:
  - benchmark
  - portability
dependencies: []
priority: medium
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Observed during TASK-506: `BenchmarkCli validate --tasks avro-external-serde` creates reference and starter workspaces
but both acceptance launches fail with `java.io.UncheckedIOException: Cannot start mvn -B -ntp test ...`.
The Windows environment supplies `mvn.cmd`; directly running the same focused Maven commands through PowerShell
succeeds for the reference (4 tests) and fails for the unimplemented starter as expected.
Resolve the Maven executable using the platform's launch conventions without changing acceptance semantics or
starting infrastructure for tasks whose hidden tests are infrastructure-free. Existing workspace-cleanup portability
issues may also be relevant, but this failure occurs before Maven starts.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Benchmark acceptance launches work with Windows mvn.cmd and Unix mvn.
- [ ] #2 Infrastructure-free reference and starter validation reports the actual test outcomes on Windows.
- [ ] #3 Executable selection and argument handling have regression tests.
<!-- AC:END -->
