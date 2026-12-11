---
id: TASK-545
title: List view operations in the security report
status: To Do
assignee: []
created_date: '2026-12-11 08:00'
labels:
  - security
  - annotation-processor
milestone: m-14
dependencies:
  - TASK-518
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
The security report of TASK-518 (`target/prefab/security-report.md`) lists the operations of aggregates. View queries
and `ViewCommands` operations are also exposed over REST with their own `@Security` rule, but the writers that
create them (`ViewWriter`, `ViewCommandWriter`) hand their `ViewOperations` to the frontends directly, so
`SecurityReportPlugin.writeGlobalFiles` never sees them. A view endpoint that is reachable anonymously is therefore
missing from the report, and the generated security conformance test only covers aggregate endpoints.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The security report lists every view query and view command operation with method, path, access rule and frontends
- [ ] #2 `@Security(publicAccess = true)` on a view operation is honoured by the report and by the generated conformance test
- [ ] #3 Documentation (security guide, generated artefacts §6.14) no longer says the report covers aggregate operations only
<!-- AC:END -->
