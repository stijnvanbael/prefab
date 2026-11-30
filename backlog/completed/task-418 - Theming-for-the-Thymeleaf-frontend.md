---
id: TASK-418
title: Theming for the Thymeleaf frontend
status: Done
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-30 15:00'
labels:
  - frontend
  - thymeleaf
  - feature
milestone: m-9
dependencies:
  - TASK-414
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Make the Thymeleaf frontend fully themable on the model of TASK-414: every color, font, spacing, radius and component
style comes from documented design tokens, and a theme can replace tokens, CSS, assets and templates.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 All styles of the default theme derive from documented CSS custom properties; no hard-coded colors in templates
- [x] #2 A theme is selected by configuration, and a theme packaged as a jar can override tokens, CSS, assets and templates
- [x] #3 Light and dark mode are supported, following the user's preference by default
- [x] #4 The default theme meets WCAG 2.2 AA for contrast, focus visibility and form labelling, checked by an automated test
- [x] #5 The feature guide shows how to create and package a theme, with a second example theme in the repository
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Follow [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md): select a theme with `prefab.thymeleaf.theme` (default `default`); package templates under `META-INF/prefab/themes/<id>/templates/prefab/**`, and static assets/tokens under that theme's `static/` tree. Application template and asset overrides win over the selected theme. Use an explicit resource handler for jar assets rather than assuming Spring Boot serves `META-INF` resources. The built-in theme needs no frontend build step and uses `prefers-color-scheme` for its light/dark token sets. The TASK-414 prototype tests logical template selection and resource presence, but not HTTP asset serving or WCAG conformance.

## Implementation (done)

- `tokens.css` (documented `--prefab-*` custom properties, light set plus `prefers-color-scheme: dark` set) and
  `components.css` replace the inline `shell-style` fragment; templates have no color or inline style. The layout links the
  stylesheets through `prefab/fragments/styles`.
- `prefab.thymeleaf.theme` selects a theme (`PrefabThemes`): discovered through
  `META-INF/prefab/themes/<id>/theme.properties`, unknown/invalid/duplicate id fails startup naming the id. The theme's
  templates sit between the application's and Prefab's (order 10/15/20); `ScreenViews` also finds type-specific pages in the theme.
- `PrefabThemeResources` serves `/prefab/theme/**` from the application's `static/prefab/theme/`, the theme's `static/` and
  Prefab's static files only (tested over MockMvc, including traversal attempts and an unselected theme).
- Added `prefab.thymeleaf.stylesheets` so an application adds brand CSS (after the theme's) without copying tokens.
- WCAG: `ThemeAccessibilityTest` checks token contrast in both schemes, `:focus-visible`, no literal colors, labels of every form
  input and filter, and the page landmarks. `ThemeAccessibility` is published in the module's test-jar.
- Second theme: `examples/theme-high-contrast` (tokens, extra CSS, an image, a template override; 7:1 text contrast), verified
  by `HighContrastThemeTest`.
- Docs: feature guide 7.22 "Themes", configuration, extension points, cheat sheet row, recipe `thymeleaf-theme`, benchmark task
  `thymeleaf-theme` (validated: reference passes, starter fails), decision-017 notes. The generated per-project agent context
  does not mention Thymeleaf screens, so it needs no change.
- Out of scope: a user-selectable light/dark toggle (configuration selects the theme only, per decision-017), manual review of
  zoom/screen-reader behaviour. `PrefabThymeleafProperties` gained `theme` and `stylesheets` components (public record
  constructor changed; no code outside the module constructs it).
<!-- SECTION:NOTES:END -->
