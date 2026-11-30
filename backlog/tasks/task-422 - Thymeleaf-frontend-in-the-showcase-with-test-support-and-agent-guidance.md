---
id: TASK-422
title: Thymeleaf frontend in the showcase, with test support and agent guidance
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
labels:
  - frontend
  - thymeleaf
  - testing
  - documentation
milestone: m-9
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
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The showcase has a Thymeleaf UI for its aggregates and views, with one customized page and a custom theme
- [ ] #2 Screen tests run without a browser (MockMvc with an HTML assertion helper), plus a small set of browser tests for JavaScript-enhanced behaviour
- [ ] #3 modules.md, the feature guide, the cheat sheet, a recipe and the per-project agent context describe the frontend
- [ ] #4 A benchmark task asks an agent to customize a generated screen
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Follow [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md). The TASK-414 prototype under `backlog/prototypes/task-414` is deliberately smaller than this showcase integration: it verifies shared Thymeleaf template composition, application > theme > default resolution, and config-based theme choice with operation-shaped `Product` and child `ProductVariant` fixtures. This task must prove the generated controllers/services, security, validation, real static-resource handling, theme jar packaging and browser enhancement in the showcase; do not treat prototype fixtures as production generation behavior.
<!-- SECTION:NOTES:END -->
