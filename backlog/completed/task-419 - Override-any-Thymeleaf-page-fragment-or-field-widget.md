---
id: TASK-419
title: Override any Thymeleaf page, fragment or field widget
status: Done
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-30 21:54'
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
- [x] #1 An application can replace a whole page, a named fragment of a page, or the widget of one field, by convention-based template paths
- [x] #2 Widgets can be registered per Java type and per field (for example a map widget for a location value object)
- [x] #3 Overrides keep working when the aggregate gains or loses fields; overrides that refer to a removed field or fragment are reported clearly at startup or in a test, never ignored silently
- [x] #4 An application can copy (eject) the default template of one screen as a starting point with a documented command
- [x] #5 The extension point guide and a recipe cover each customization level
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Follow [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md): resolve each logical name with application > configured theme > Prefab default precedence. Application templates live under `templates/prefab/**`, theme templates under `META-INF/prefab/themes/<id>/templates/prefab/**`, and built-ins under `META-INF/prefab/thymeleaf/templates/prefab/**`. Generated screen manifests provide stable aggregate/view identity, screen kinds and response/request field paths and Java types. Named fragments and field/type display widgets resolve application-first, then theme, then Prefab defaults; field-specific widgets precede type widgets within each layer. Input widgets use the separate `prefab/inputs/` namespace. Nested record and collection paths are represented with dot paths and `[]`; startup validation reports unknown/stale page, fragment, field and type override paths. Shared pages delegate to replaceable named fallback fragments, preserving default rendering and empty-value behavior.

`TemplateEjector` supports copying one default screen template and its documented command. Extension-point and feature guides, generated-artefact guidance, the agent cheat sheet, recipe/index, and the `thymeleaf-overrides` benchmark task now cover the customization conventions. Tests passed: 199 Thymeleaf tests and 18 benchmark/documentation tests. The benchmark reference acceptance test passed and the unchanged starter failed it as expected; the validator reports an existing Windows workspace-cleanup error after the reference passes (also noted in completed benchmark tasks TASK-353 and TASK-400). Localization and display metadata remain explicitly deferred to TASK-420.
<!-- SECTION:NOTES:END -->
