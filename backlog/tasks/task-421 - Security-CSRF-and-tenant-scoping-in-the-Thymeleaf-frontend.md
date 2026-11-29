---
id: TASK-421
title: Security, CSRF and tenant scoping in the Thymeleaf frontend
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
labels:
  - frontend
  - thymeleaf
  - security
milestone: m-9
dependencies:
  - TASK-414
  - TASK-415
  - TASK-416
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
The Thymeleaf frontend uses session-based browser authentication rather than bearer tokens. Make sure the generated
screens are as secure as the REST endpoints they mirror.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Every screen and action enforces the `@Security` of its operation in the shared service layer; tests cover a denied user
- [ ] #2 Actions, links and navigation entries the current user may not use are not rendered
- [ ] #3 All forms carry CSRF tokens, and the frontend works with Spring Security form login and OAuth2 login
- [ ] #4 Tenant scoping applies to every list, detail, picker and count
- [ ] #5 Output is escaped by default; any unescaped rendering in widgets is reviewed and documented
<!-- AC:END -->
