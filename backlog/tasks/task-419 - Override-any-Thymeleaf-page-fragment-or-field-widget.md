---
id: TASK-419
title: Override any Thymeleaf page, fragment or field widget
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
labels:
  - frontend
  - thymeleaf
  - feature
  - extension-point
milestone: m-9
dependencies:
  - TASK-414
  - TASK-415
  - TASK-416
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Every generated view must be customizable at every level, so applications never need to fork Prefab to change one
detail, and keep the generated behaviour for everything they did not override.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An application can replace a whole page, a named fragment of a page, or the widget of one field, by convention-based template paths
- [ ] #2 Widgets can be registered per Java type and per field (for example a map widget for a location value object)
- [ ] #3 Overrides keep working when the aggregate gains or loses fields; overrides that refer to a removed field or fragment are reported clearly at startup or in a test, never ignored silently
- [ ] #4 An application can copy (eject) the default template of one screen as a starting point with a documented command
- [ ] #5 The extension point guide and a recipe cover each customization level
<!-- AC:END -->
