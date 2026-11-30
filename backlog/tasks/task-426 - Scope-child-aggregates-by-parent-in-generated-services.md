---
id: TASK-426
title: Scope child aggregates by parent in generated services
status: To Do
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-11-29 20:30'
labels:
  - frontend
  - security
milestone: m-8
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
For child aggregates (`@Parent`), controllers call `service.belongsToParent(parentId, id)` before get by id, update,
delete, download and stream, and answer 404 otherwise (`ControllerUtil.guardParent`). The service methods accept any
id, so another frontend reaches a child through any parent (decision-016, gap G3).

Add parent-scoped service operations (overloads, so existing signatures stay a stable contract per decision-009) and
let REST use them.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Generated services offer parent-scoped get by id, update, delete, download and stream for child aggregates that return not found for a foreign parent
- [ ] #2 Generated REST controllers delegate to them; `guardParent` logic no longer lives in controllers
- [ ] #3 Existing service signatures keep working
- [ ] #4 Tests cover access through the wrong parent at service and REST level
<!-- AC:END -->
