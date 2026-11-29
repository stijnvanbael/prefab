---
id: task-029
title: Soft delete for aggregates
status: To Do
assignee: []
created_date: '2025-10-10 13:39'
updated_date: '2026-11-29 12:00'
labels:
  - feature
  - persistence
dependencies: []
priority: medium
ordinal: 460.9375
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Many business applications must not physically delete records (audit, legal retention, undo). Support a soft-delete
mode for `@Delete` (for example `@Delete(soft = true)`) that marks the aggregate as deleted instead of removing it.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Soft-deleted aggregates are excluded from get by id, lists, filters, autocomplete, counts and `Reference` lookups by default
- [ ] #2 The deletion timestamp (and actor when auditing is enabled) is stored; the migration adds the column
- [ ] #3 Event handlers and unique `@Indexed` constraints have defined behaviour for soft-deleted records
- [ ] #4 Works on PostgreSQL, MongoDB and the in-memory backend
- [ ] #5 Restore and purge are either supported or explicitly out of scope; annotation reference, cheat sheet and recipe are updated
<!-- AC:END -->
