---
id: TASK-546
title: Apply owner and tenant scope to aggregate parameters
status: To Do
assignee: []
created_date: '2026-12-11 12:00'
labels:
  - security
  - bug
milestone: m-15
dependencies:
  - TASK-519
references:
  - backlog/decisions/decision-029 - Fail-closed-owner-scoping-for-aggregates.md
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Side issue of TASK-519. `AggregateParameterPlugin` loads an aggregate that an `@Update` or `@Create` operation receives
by id from the repository, without the tenant or owner scope that the generated services apply. A user can pass the id of
another user's (or tenant's) record as a parameter and have the operation act on it, or learn that it exists from the
response. Apply the same scope as `getById` so a foreign aggregate answers 404.

Also review the event handler and `@ByReference` paths: they are unscoped by design (decision-029), but check that a
handler cannot be made to touch another owner's aggregate through request input.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An aggregate parameter that belongs to another owner or tenant answers 404, with a test per scope kind
- [ ] #2 Recipe, feature guide and the known-limits text no longer list the gap
<!-- AC:END -->
