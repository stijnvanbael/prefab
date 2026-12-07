---
id: TASK-422
title: Thymeleaf frontend in the showcase, with test support and agent guidance
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-12-07 12:00'
labels:
  - frontend
  - thymeleaf
  - testing
  - documentation
milestone: m-14
dependencies:
  - TASK-415
  - TASK-416
  - TASK-417
  - TASK-418
  - TASK-419
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Prove the Thymeleaf frontend on the showcase and make it usable for agents: a generated or documented way to test
screens, a showcase UI covering every screen type, and the guidance required by the living-document rule.

**Status 2026-12-07 (milestone m-14 scouting).** AC #3 and #4 are met by the work of TASK-415 to TASK-419: modules.md,
feature guide 7.22, the cheat sheet entry, five Thymeleaf recipes and `ThymeleafFrontendPlugin.agentContextSection`
describe the frontend, and `benchmark/tasks/thymeleaf-overrides` asks an agent to customize the generated detail screen
(four more Thymeleaf benchmark tasks exist). What remains:

- **Showcase UI.** No showcase variant depends on `prefab-thymeleaf` yet; only `examples/theme-high-contrast` uses it.
- **Screen test support for applications.** REST gets generated test clients; screens get nothing. The Thymeleaf
  module's own `ScreenFixture` is test-only, and the benchmark's hidden acceptance tests (for example
  `BookScreensAcceptanceTest`) assert on MockMvc HTML by hand. Ship a small helper (MockMvc request plus HTML
  assertions on rows, fields, links, actions and form errors), in `prefab-test` or a `prefab-thymeleaf` test artifact,
  and use it in the showcase and the benchmark tasks.

This task is required for the graduation of the frontend (TASK-493).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The showcase has a Thymeleaf UI for its aggregates and views, with one customized page and a custom theme
- [ ] #2 Screen tests run without a browser (MockMvc with an HTML assertion helper), plus a small set of browser tests for JavaScript-enhanced behaviour
- [x] #3 modules.md, the feature guide, the cheat sheet, a recipe and the per-project agent context describe the frontend
- [x] #4 A benchmark task asks an agent to customize a generated screen
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Follow [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md). The TASK-414 prototype under `backlog/prototypes/task-414` is deliberately smaller than this showcase integration: it verifies shared Thymeleaf template composition, application > theme > default resolution, and config-based theme choice with operation-shaped `Product` and child `ProductVariant` fixtures. This task must prove the generated controllers/services, security, validation, real static-resource handling, theme jar packaging and browser enhancement in the showcase; do not treat prototype fixtures as production generation behavior.
<!-- SECTION:NOTES:END -->
