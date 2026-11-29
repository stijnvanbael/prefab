---
id: TASK-417
title: Thymeleaf application shell and navigation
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
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Provide the layout around the generated screens: header, navigation across aggregates and views, breadcrumbs for
parent/child paths, the current user, flash messages and a landing page. Applications must be able to add their own
pages to the same shell and navigation.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A default layout with navigation to every exposed aggregate and view, configurable order and grouping
- [ ] #2 Breadcrumbs follow `@Parent` paths
- [ ] #3 Hand-written Thymeleaf pages can use the same layout and appear in the navigation
- [ ] #4 The shell is responsive and keyboard navigable
<!-- AC:END -->
