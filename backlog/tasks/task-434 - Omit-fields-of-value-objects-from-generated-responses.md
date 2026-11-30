---
id: TASK-434
title: Omit fields of value objects from generated responses
status: To Do
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-11-29 20:30'
labels:
  - feature
  - rest
  - security
  - frontend
dependencies:
  - TASK-042
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`@Omit` (TASK-042, decision-018) only works on fields of an aggregate root or a polymorphic subtype. A component of a
value object, for example `credentials.secret`, is rejected at compile time because the value object record is shared
by the response, persistence (including `@DbDocument` JSONB) and events, so a serialization-level omission would also
drop the value from storage.

Decide how a nested field can be kept out of responses of every frontend, probably with a generated response type per
value object that has omitted components, and implement it. Keep the rule in the shared manifest layer
(`ClassManifest.responseFields()`), not in one frontend.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `@Omit` on a component of a value object (also inside lists and optional values) leaves it out of generated responses of the REST frontend and any other frontend
- [ ] #2 The component stays persisted and in events; the same value object stays usable in request records
- [ ] #3 Annotation reference, cheat sheet and recipe are updated; the compile error for value objects is removed
<!-- AC:END -->
