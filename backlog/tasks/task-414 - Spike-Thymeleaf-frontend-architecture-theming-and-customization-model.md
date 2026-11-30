---
id: TASK-414
title: 'Spike: Thymeleaf frontend architecture, theming and customization model'
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 20:30'
labels:
  - spike
  - frontend
  - thymeleaf
milestone: m-9
dependencies:
  - TASK-411
priority: high
type: spike
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Decide how the Thymeleaf frontend is generated and, above all, how it is themed and customized, before building it.

To prototype on two showcase aggregates (one with a parent, filters and a `Reference`):

- What is generated: Java controllers per screen on the frontend contract (TASK-411) plus a library of shared
  templates and fragments, versus generated templates per aggregate. Prefer as little generated HTML as possible so
  upgrades reach applications.
- Customization model: template resolution order (application > theme > Prefab defaults), overriding a whole page, a
  named fragment, or one field widget; per-type and per-field widget registration; how an override keeps working
  when the aggregate gains a field.
- Theming model: design tokens as CSS custom properties, theme packaging (a jar with templates, CSS and assets),
  selection by configuration, dark mode, no build step required for the default theme.
- Interaction model: plain server-rendered pages with optional progressive enhancement (for example htmx) for
  filtering, paging and inline validation; no SPA.
- Which display metadata is missing (labels, display field of a referenced aggregate, field order, hidden fields) and
  where it comes from (message bundles, conventions, annotations). Absorbs the admin-UI part of TASK-380.

Decision-016 fixes the frontend side: the Thymeleaf frontend has id `Frontend.THYMELEAF` and default policy
`ALL_PUBLIC`, generates its controllers from the operation model (TASK-430), relies on service-level validation
(TASK-425) for form feedback and on service-level authorization and parent scoping (TASK-424, TASK-426), and owns its
representation of results. This spike only decides generation, customization and theming.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An ADR records the generation, customization and theming model with the rejected alternatives
- [ ] #2 The prototype renders list, detail and a create form for two showcase aggregates, with one page, one fragment and one field widget overridden by the application
- [ ] #3 The prototype switches between two themes by configuration only
- [ ] #4 Missing metadata is listed and assigned to TASK-420 or new tasks; TASK-415 to TASK-422 are updated to match the decision
<!-- AC:END -->
