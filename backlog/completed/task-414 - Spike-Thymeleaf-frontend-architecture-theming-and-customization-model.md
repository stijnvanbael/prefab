---
id: TASK-414
title: 'Spike: Thymeleaf frontend architecture, theming and customization model'
status: Done
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-30 07:45'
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
(TASK-425) for form feedback and on service-level parent scoping (TASK-426), enforces operation `Access` in its
generated controllers (decision-016; TASK-424 was rejected), and owns its representation of results. This spike
only decides generation, customization and theming.
<!-- SECTION:DESCRIPTION:END -->

## Analysis

Decision-016 already fixes the frontend boundary: `prefab-thymeleaf` contributes a frontend plugin and generates
adapters from the shared operation model; it does not add service methods or call generated REST controllers. The
showcase provides useful real cases: `Product` has filters, a `Reference<Category>`, and a binary image;
`ProductVariant` is a child of `Product`; `Customer` demonstrates the distinction between an API-omitted field and
screen-only presentation metadata.

The prototype proves the view layer independently of the not-yet-implemented TASK-430 operation model. It uses
representative operation-shaped screen models for `Product` and `ProductVariant`; these hand-written fixtures are
not the eventual code-generation API. It uses Thymeleaf's real template engine and exercises all three layers
(application, selected theme, built-in defaults), not merely template path strings.

The selected direction is:

- Generate thin Java screen controllers from the operation model, one per aggregate or view, and use shared
  list/detail/form templates and fragments. Do not generate HTML per aggregate.
- Resolve each logical template deterministically in application > selected theme > Prefab default order. Package
  themes as ordinary jars with templates, CSS tokens and static assets; select one with application configuration.
- Let fields absent from an application override continue through the shared field renderer. Resolve widgets by
  field override, then Java type, then default widget; detect stale override paths in a test/startup check rather
  than silently ignoring them.
- Keep server-rendered HTML and URL-based list state as the baseline. Add htmx only as progressive enhancement;
  forms, filtering and paging must remain usable without JavaScript.
- Keep labels, ordering, help, screen visibility, enum labels and reference display-field metadata presentation-only;
  do not change REST response shape. Prefer message-bundle conventions and readable name-based defaults, adding
  annotations only for metadata conventions cannot express.

Prototype tests demonstrate page, fragment and field-widget overrides and configuration-only theme selection.
Decision-017 records the accepted model and alternatives; TASK-415 through TASK-422 now contain aligned
implementation notes.

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 An ADR records the generation, customization and theming model with the rejected alternatives
- [x] #2 The prototype renders list, detail and a create form for two showcase aggregates, with one page, one fragment and one field widget overridden by the application
- [x] #3 The prototype switches between two themes by configuration only
- [x] #4 Missing metadata is listed and assigned to TASK-420 or new tasks; TASK-415 to TASK-422 are updated to match the decision
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Accepted the view-layer model in [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md):
thin generated controllers from the TASK-430 operation model plus shared Thymeleaf pages/fragments/widgets, with
explicit application > configured theme > Prefab default resolution. A theme is a dependency jar selected by
`prefab.thymeleaf.theme`; default CSS tokens follow the user's color-scheme preference. Server rendering and URL
state are the baseline, with optional progressive enhancement.

The independent prototype at `backlog/prototypes/task-414` renders list, detail and create forms for operation-shaped
`Product` and `ProductVariant` fixtures. Tests prove application page, fragment and field widget overrides and
configuration-only light/dark theme selection using resource layouts that mirror theme jars. It intentionally does
not package separate theme jars, generate controllers, or test service, security, CSRF, HTTP resource serving or
browser behavior.

Display labels/help/enum labels, reference display fields, order, screen-only visibility and localization are
assigned to TASK-420; `@Omit` remains a response-contract concern. TASK-415 through TASK-422 now carry implementation
notes aligned to the decision. Static jar-resource serving and override stale-path validation are explicit follow-up
implementation responsibilities in TASK-418 and TASK-419 respectively.
<!-- SECTION:NOTES:END -->
