---
id: TASK-419
title: Override any Thymeleaf page, fragment or field widget
status: In Progress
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
- [x] #4 An application can copy (eject) the default template of one screen as a starting point with a documented command
- [ ] #5 The extension point guide and a recipe cover each customization level
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Follow [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md): resolve each logical name with application > configured theme > Prefab default precedence. Use application templates under `templates/prefab/**`, theme templates under `META-INF/prefab/themes/<id>/templates/prefab/**`, and built-ins under `META-INF/prefab/thymeleaf/templates/prefab/**`. Use stable fully qualified aggregate/view identity plus screen kind for page names, named fragment IDs, and field/type widget IDs. Within each layer, field-specific widgets are considered before Java-type widgets. Shared templates iterate current operation fields so added fields receive default widgets without template edits. Generate a screen manifest and validate application/theme override references to catch stale paths. The prototype proves a page, fragment and field widget replacement; it does not yet validate stale names or provide the ejection command.

Analysis: The production module already resolves type-specific pages and global shared templates by layer, but
its input/value widgets select only a presentation kind and its screen models do not retain declared field types.
The implementation must carry stable screen and field metadata through generated controllers, form building and
shared fragments; validate overrides against generated screen metadata, including views and nested fields; and
document and test packaged-resource discovery, precedence and a single-screen ejection workflow. Existing page
resolution must remain compatible. TASK-414, TASK-415 and TASK-416 are completed.

Implementation in progress: Added a standalone `TemplateEjector` command to copy a built-in list, detail, form or
confirmation page into a type-specific application override without overwriting existing files. Documented it in the
extension guide and screen recipe. The remaining page-fragment and per-field/type widget resolution, generated
manifest, stale-override validation, end-to-end coverage and associated agent/benchmark guidance are not implemented.
The benchmark for all customization levels remains part of the unfinished work rather than treating ejection alone
as evidence for the complete override contract.
<!-- SECTION:NOTES:END -->
