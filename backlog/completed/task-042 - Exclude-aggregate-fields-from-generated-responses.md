---
id: task-042
title: Exclude aggregate fields from generated responses
status: To Do
assignee: []
created_date: '2025-11-29 11:08'
updated_date: '2026-11-29 12:00'
labels:
  - feature
  - rest
  - security
dependencies: []
priority: medium
ordinal: 484.375
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Some aggregate fields must never leave the server through generated responses: password hashes, internal scores,
embeddings. Today the workaround is a `@ViewOf` view without the field, which needs an extra record and endpoint.
Provide a field-level way to omit a field from generated responses (and from frontends other than REST) while keeping
it persisted and available to domain logic. Principal-dependent visibility is out of scope (TASK-322).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A field-level annotation or attribute omits the field from generated response records, OpenAPI, test clients and mothers of responses
- [ ] #2 The field remains persisted, in events where declared, and usable by domain methods
- [ ] #3 A request record never accepts an omitted field unless explicitly declared as write-only
- [ ] #4 Annotation reference, cheat sheet and recipe are updated
<!-- AC:END -->
