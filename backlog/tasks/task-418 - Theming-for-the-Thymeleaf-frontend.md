---
id: TASK-418
title: Theming for the Thymeleaf frontend
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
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
- [ ] #1 All styles of the default theme derive from documented CSS custom properties; no hard-coded colors in templates
- [ ] #2 A theme is selected by configuration, and a theme packaged as a jar can override tokens, CSS, assets and templates
- [ ] #3 Light and dark mode are supported, following the user's preference by default
- [ ] #4 The default theme meets WCAG 2.2 AA for contrast, focus visibility and form labelling, checked by an automated test
- [ ] #5 The feature guide shows how to create and package a theme, with a second example theme in the repository
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Follow [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md): select a theme with `prefab.thymeleaf.theme` (default `default`); package templates under `META-INF/prefab/themes/<id>/templates/prefab/**`, and static assets/tokens under that theme's `static/` tree. Application template and asset overrides win over the selected theme. Use an explicit resource handler for jar assets rather than assuming Spring Boot serves `META-INF` resources. The built-in theme needs no frontend build step and uses `prefers-color-scheme` for its light/dark token sets. The TASK-414 prototype tests logical template selection and resource presence, but not HTTP asset serving or WCAG conformance.
<!-- SECTION:NOTES:END -->
