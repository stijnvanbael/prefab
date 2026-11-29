---
id: task-075
title: Name foreign key constraints in generated migrations
status: To Do
assignee: []
created_date: '2026-01-07 08:46'
updated_date: '2026-11-29 12:00'
labels:
  - persistence
  - database-migrations
dependencies: []
priority: low
ordinal: 457.03125
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Generated migrations declare most foreign keys inline (`"order" VARCHAR(255) NOT NULL REFERENCES "order"("id")`), so
PostgreSQL picks the constraint name. A later migration that has to drop or change the constraint must guess that
name. Only composite child-table keys get an explicit `ForeignKeyConstraint` today. Generate every foreign key as a
named table constraint.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Every generated foreign key is a named constraint following one documented naming rule (within PostgreSQL's identifier length)
- [ ] #2 Migration replay recognises the old inline form, so existing applications get no redundant migration; a documented, opt-in migration renames existing constraints
- [ ] #3 Dropping a reference field or child table drops its constraint by name
- [ ] #4 database-migrations.md is updated
<!-- AC:END -->
