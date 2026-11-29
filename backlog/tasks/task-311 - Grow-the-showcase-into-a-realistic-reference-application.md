---
id: TASK-311
title: Grow the showcase into a realistic reference application
status: To Do
assignee: []
created_date: '2026-11-16 15:43'
updated_date: '2026-11-29 12:00'
labels:
  - examples
  - documentation
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
The shop showcase (TASK-337) now demonstrates most features on one domain with technology variants. It is still a
collection of feature slices rather than a realistic application. Extend it, rather than building a separate
application, until it shows complete business workflows end to end.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 At least three documented end-to-end workflows across aggregates, including one failure and compensation path
- [ ] #2 Tenant-aware security, observability and at least one supported customization hook are exercised by those workflows
- [ ] #3 Deterministic seed data and end-to-end tests for successful, unauthorized and failed/retried operations
- [ ] #4 A short document explains generated versus hand-written code and why each escape hatch is used
- [ ] #5 Missing framework capabilities found along the way are recorded as tasks instead of being worked around silently
<!-- AC:END -->
