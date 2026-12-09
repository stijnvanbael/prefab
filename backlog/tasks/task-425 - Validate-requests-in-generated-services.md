---
id: TASK-425
title: Validate requests in generated services
status: To Do
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-12-09 12:00'
labels:
  - frontend
  - validation
milestone: m-15
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Generated services declare `@Valid` on request parameters but are not `@Validated`, so the annotation is inert;
only `@Valid @RequestBody` on controllers validates. `@ContentType` and `@FileSize` on binary parts are checked by
Spring MVC on controller parameters only (decision-016, gap G2). Other frontends and in-process callers get no
validation.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Generated aggregate, view-command and polymorphic services validate request records and binary constraints, raising `ConstraintViolationException`
- [ ] #2 REST keeps its current validation error responses (status, field paths and messages)
- [ ] #3 Tests cover a service call with an invalid request and the unchanged REST response
- [ ] #4 Reference docs and the validation recipe describe service-level validation
<!-- AC:END -->
