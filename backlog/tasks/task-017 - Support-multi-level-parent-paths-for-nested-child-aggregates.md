---
id: task-017
title: Support multi-level parent paths for nested child aggregates
status: To Do
assignee: []
created_date: '2025-10-10 13:36'
updated_date: '2026-11-29 12:00'
labels:
  - rest
dependencies: []
priority: low
ordinal: 851.5625
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`@Parent` scopes a child aggregate under one parent (`/orders/{orderId}/order-lines`, scoped since TASK-355). A child of
a child, such as a shipment line under an order line under an order, gets only its direct parent in the path. Support
nesting several levels deep so every ancestor appears in the path and is checked.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An aggregate whose `@Parent` itself has a `@Parent` is exposed under the full ancestor path
- [ ] #2 Every operation checks the complete chain: a record under the wrong grandparent answers 404
- [ ] #3 Test clients, Location headers, OpenAPI and the agent context reflect the full path
- [ ] #4 A depth limit or cycle produces a clear compile error
- [ ] #5 The `@Parent` documentation, cheat sheet entry and recipe describe nested parents
<!-- AC:END -->
