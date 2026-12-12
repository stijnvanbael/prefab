---
id: TASK-426
title: Scope child aggregates by parent in generated services
status: Done
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-12-12 12:00'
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
- [x] #1 Generated services offer parent-scoped get by id, update, delete, download and stream for child aggregates that return not found for a foreign parent
- [x] #2 Generated REST controllers delegate to them; `guardParent` logic no longer lives in controllers
- [x] #3 Existing service signatures keep working
- [x] #4 Tests cover access through the wrong parent at service and REST level
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Design.** `ParentScopedServiceMethods` (annotation-processor) runs after the plugins have written the service of an
aggregate or polymorphic aggregate with a `@Parent`. For every get by id, update, async update and delete operation of
the operation model (`AggregateOperations`) it finds the generated service method and adds an overload with the parent id
(`ParentRef.idParameter()`) as first parameter. The overload calls `belongsToParent` and then delegates to the unscoped
method, so tenant, owner and audit handling stay in one place. A foreign parent gives `Optional.empty()` (lookups and
updates) or a `NotFoundException` (delete, same message as an absent aggregate). Adding a parameter cannot clash with
another method of the same name, so no clash handling is needed.

**Download and stream** call `getById` in the controller, so they are scoped by `getById(parentId, id)`; there is no
separate service method for them.

**REST.** `ControllerUtil.guardParent*` became `addParentPathVariable*` (adds the path variable and returns its name)
plus `scopedArguments`; the get by id, update (including polymorphic dispatch), delete, download and stream writers pass
the parent id to the service. Controllers no longer contain `belongsToParent`. Status codes are unchanged (`404`).

**Unchanged on purpose.** Existing service signatures and `belongsToParent` (decision-009). The Thymeleaf screen
controllers still call `belongsToParent`; they work as before and can move to the scoped overloads separately. The
create-or-update (upsert) path has no parent check today and is not part of this task.

**Tests.** `ChildAggregateScopeTest` (generated service overloads, controller delegation); `ProductVariantIntegrationTest`
in the showcase (REST and service level, wrong parent for get, update and delete; `ProductVariant` gained `@Update` and
`@Delete` for it); the `rest-parent-child` benchmark task checks the service overloads.

**Docs.** `@Parent` reference, generated-artefacts §6.2, cheat sheet row, changelog, decision-016 gap G3. No recipe
covers nested resources, so none changed.
<!-- SECTION:NOTES:END -->
