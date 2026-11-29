---
id: TASK-416
title: Thymeleaf create and update forms with validation feedback
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
labels:
  - frontend
  - thymeleaf
  - feature
milestone: m-9
dependencies:
  - TASK-414
  - TASK-415
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Generate forms from the request records of `@Create` and `@Update` operations, and actions for the remaining
operations.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Create and update forms are generated from request records, including nested records, lists, enums, dates and binary uploads
- [ ] #2 Bean Validation constraints are reflected in the inputs, and server-side validation errors are shown per field and per form without losing input
- [ ] #3 `Reference` inputs use `@Autocomplete` endpoints when available and a select otherwise
- [ ] #4 `@Update` operations without input render as actions; `@Delete` asks for confirmation
- [ ] #5 `ViewOf` forms (`@ViewOf` + `@Create`) and `ViewCommands` render as forms too
- [ ] #6 Successful operations redirect (post/redirect/get) with a flash message
<!-- AC:END -->
