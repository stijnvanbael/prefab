---
id: TASK-417
title: Thymeleaf application shell and navigation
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
- [x] #1 A default layout with navigation to every exposed aggregate and view, configurable order and grouping
- [x] #2 Breadcrumbs follow `@Parent` paths
- [x] #3 Hand-written Thymeleaf pages can use the same layout and appear in the navigation
- [x] #4 The shell is responsive and keyboard navigable
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Follow [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md): the shell is a shared default layout and fragments, not generated per aggregate. Build generated navigation and breadcrumbs from exposed operations and parent context; allow an application contributor to add hand-written page links without replacing the shell. Hide links/actions the current user cannot use, but rely on service authorization for enforcement. Keep navigation keyboard accessible and compatible with the selected theme's design tokens.
<!-- SECTION:NOTES:END -->

## Implementation Notes

<!-- SECTION:IMPLEMENTATION_NOTES:BEGIN -->
- **One shell, no per-aggregate HTML.** `prefab/fragments/layout :: page(title, content)` now renders a skip link, the
  header (`fragments/header`: title, main navigation, signed-in user), the breadcrumbs (`fragments/breadcrumbs`), the flash
  message and the page. Styling is the inline fragment `fragments/shell-style` (CSS custom properties, light/dark via
  `prefers-color-scheme`), because the static resource handler and themes belong to TASK-418. The screen templates lost
  their own breadcrumb `<nav>`.
- **The shell is reached as `#prefab`**, a Thymeleaf expression object (`PrefabShellDialect`, an `IExpressionObjectDialect`
  that Spring Boot adds to its engine). A bean reference (`@prefabShell`) was tried first and dropped: it needs the
  application context on the view, which breaks standalone MockMvc tests and is no better for applications. With the
  dialect a hand-written controller needs nothing in its model, which is what AC #3 needs.
- **Navigation (AC #1).** Generated controllers of top-level aggregates and views with a list implement the public SPI
  `NavigationContributor` (`entries()` carries the list's `@PreAuthorize`; `Navigation` skips a contributor whose call fails
  with an access exception, as `ChildSections` does, so links the user may not open are hidden - enforcement stays in the
  service). A child's list needs a parent, so it has no entry. Order, grouping, label and visibility are configured per entry
  key (the last path segment, `products`) under `prefab.thymeleaf.navigation.{groups,items.<key>.*}` (`PrefabThymeleafProperties`).
  Ungrouped entries come first, configured groups in order, other groups alphabetically; same key = shown once (warning).
- **Breadcrumbs follow `@Parent` paths (AC #2) from the URL.** Every controller implements `ScreenRouteProvider` (route
  template with `{}` per path variable, singular, plural, whether a list/detail screen exists). `Breadcrumbs` walks the
  prefixes of the request path and names each by the matching route: collection = plural, item = singular, so
  `/ui/products/p-1/product-variants/v-1/edit` becomes `Home / Products / Product / Product variants / Product variant / Edit`.
  The last step is the page (its `Titled.title()`), `new` is not an item, a step without a screen is not a link, and an
  unknown page is named by its navigation entry or its path. Chosen over generating a trail per handler: no generator change
  per screen, errors and forms are covered, and it works for pages the application adds under a generated route.
- **Landing page.** `LandingController` serves `prefab.thymeleaf.home-path` (default `/ui`) with `prefab/screens/landing`
  unless `prefab.thymeleaf.landing=false`; it lists the same groups as the navigation.
- **Responsive and keyboard navigable (AC #4).** Plain links (no script), a skip link to `<main id="main">`, visible
  `:focus-visible` outlines, `aria-current="page"` on the current link and breadcrumb, labelled `<nav>` landmarks, and a
  navigation that wraps/stacks below 40rem. Not measured against WCAG contrast yet: TASK-418 owns the checks per theme.
- Hrefs of the shell go through `@{...}` (context path aware); the older screen links do not yet use it, which is
  harmless without a context path.
- Tests: `NavigationTest`, `BreadcrumbsTest`, `ShellScreenTest` (real engine and generated controllers; a hand-written
  `ReportsPage`), auto-configuration tests (beans, properties binding, Boot's engine knows the dialect), generation
  assertions. Benchmark task `thymeleaf-shell` validated end to end in a real Spring Boot application (reference passes,
  starter fails). Docs: feature guide 7.22 "Application shell and navigation", generated artefacts 6.16, configuration,
  modules, extension points, cheat sheet row, recipe `thymeleaf-shell`, and the agent context "Navigation and shell" section.
- Follow-ups: login/logout links and CSRF (TASK-421), themes and the stylesheet as a static resource (TASK-418), message
  bundle labels for navigation (TASK-420), hiding action buttons the user may not run.
<!-- SECTION:IMPLEMENTATION_NOTES:END -->
