---
id: TASK-492
title: Generate Thymeleaf forms for keyed operations and scalar view commands
status: To Do
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - thymeleaf
  - feature
milestone: m-14
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Feature guide 7.22 lists operations the Thymeleaf frontend skips: operations keyed by a REST path variable (a `KEY`
service parameter) and `ViewCommands` methods that take scalar body parameters get no form, and a detail screen does
not link to the forms of the `ViewCommands` of its aggregate ("Further work"). The REST frontend covers all three, so an
application that adds `prefab-thymeleaf` finds operations missing from its UI without an explanation on screen.

Close these gaps, or, for any of them that does not fit a server-rendered form, decide and document that it is out of
scope before the frontend graduates (TASK-493). Polymorphic aggregates (TASK-435) are a larger feature and stay outside
this task.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An operation with a `KEY` service parameter gets a form whose route carries the key
- [ ] #2 A `ViewCommands` method with scalar body parameters gets a form
- [ ] #3 The detail screen of an aggregate links to the forms of its `ViewCommands` the user may use
- [ ] #4 Feature guide 7.22 lists no uncovered operation shape other than polymorphic aggregates, or states why one is out of scope
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
