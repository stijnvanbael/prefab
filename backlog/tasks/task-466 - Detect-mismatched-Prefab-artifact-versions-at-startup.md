---
id: TASK-466
title: Detect mismatched Prefab artifact versions at startup
status: To Do
assignee: []
created_date: '2026-12-05 12:00'
labels:
  - api
  - diagnostics
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found in the pre-1.0 API audit of 2026-12-05 (decision-020).

The generated-code support tier may change in any minor release because generated code and the runtime must come from
the same Prefab version (decision-020). Nothing checks this: generated code from a 1.1 processor running against a 1.0
runtime fails late with `NoSuchMethodError` or `NoSuchFieldError`.

Have the processor record its version in the generated code (for example in the generated configuration) and have
the runtime compare it at startup, failing with a diagnostic that names both versions and the BOM. Adding this in 1.x
is compatible.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An application whose generated code comes from a different Prefab version than its runtime fails at startup with an actionable message
- [ ] #2 Matching versions start without a warning
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
