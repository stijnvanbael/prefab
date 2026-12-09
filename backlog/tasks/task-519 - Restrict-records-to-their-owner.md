---
id: TASK-519
title: Restrict records to their owner
status: To Do
assignee: []
created_date: '2026-12-09 12:00'
labels:
  - security
  - feature
milestone: m-15
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Broken object-level authorization (OWASP API1) is the vulnerability automated scanners find most easily: log in as
one user and request another user's record. `@Security` checks roles only, and TASK-322 (row, field and expression
security) is broad. This task is TASK-322's first thin slice: a record that belongs to a principal is only readable
and writable by that principal, unless a role grants wider access.

Sketch: mark the owner field (for example `@Owner String createdBy` or `Reference<User>`); generated services set it
on create, and apply it as a query predicate before filtering, paging and counting, the same way tenant scoping does
(TASK-106). Reuse the tenant hooks where possible.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An owner field is set from the authenticated principal on create and cannot be set through request records
- [ ] #2 Get, list, search, autocomplete, update, delete and views apply the owner predicate before paging and counting; another principal's record answers 404, never 403, so record existence is not revealed
- [ ] #3 A configurable role or authority bypasses owner scoping; ownership composes with tenant scoping and `@Security`
- [ ] #4 Postgres and MongoDB are covered; tests show two principals and an administrator on REST and Thymeleaf
- [ ] #5 TASK-322 is updated to record this slice; annotation reference, feature guide, cheat sheet, recipe and a benchmark task are added
<!-- AC:END -->
