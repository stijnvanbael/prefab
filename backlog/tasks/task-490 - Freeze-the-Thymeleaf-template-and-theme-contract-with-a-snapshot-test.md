---
id: TASK-490
title: Freeze the Thymeleaf template and theme contract with a snapshot test
status: To Do
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - thymeleaf
  - api
  - testing
milestone: m-14
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Applications customize screens through paths and names, not Java types: page overrides at
`templates/prefab/screens/{type}/{kind}.html`, named slots under `templates/prefab/fragments/screens/...`, field and type
widgets under `prefab/widgets/` and `prefab/inputs/`, the model attributes templates read, message keys
(`prefab.<Type>.<field>.label`, ...), and the design tokens a theme redefines. japicmp does not see any of these, so once
the module is API (TASK-493) a renamed slot or token would break applications silently.

`ScreenTemplateManifest` already lists template locations and message keys, and `ThemeAccessibilityTest` reads the
token files. Use them to write a snapshot of the contract (slot names per screen kind, widget and input lookup paths,
token names, message key patterns, model attribute names used by the default templates) and a test that fails when an
entry disappears or changes. Adding entries stays allowed; removing or renaming one needs a changelog entry, like an API
break.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A checked-in snapshot lists the template, slot, widget, input, message-key and design-token names the default templates and theme expose
- [ ] #2 A test fails when a snapshot entry is removed or renamed, and its message says how to record an intended change (changelog entry)
- [ ] #3 The theme guide and the overrides recipe state that these names are covered by the compatibility policy
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
