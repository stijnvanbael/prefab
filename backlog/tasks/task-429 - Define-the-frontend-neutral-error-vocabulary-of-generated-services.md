---
id: TASK-429
title: Define the frontend-neutral error vocabulary of generated services
status: In Progress
assignee: []
created_date: '2026-11-29 20:30'
updated_date: '2026-12-02 09:00'
labels:
  - frontend
  - rest
milestone: m-11
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Error semantics are partly derived in controllers: `Optional.empty()` becomes 404, `core.problem` exceptions carry
Spring MVC `@ResponseStatus`, and `delete` succeeds silently when the aggregate is absent (decision-016, gap G8).
Each new frontend would re-derive them.

Document the service error vocabulary (`Optional.empty()` = not found, `NotFoundException`, `ConflictException`,
`BadRequestException`, `ConstraintViolationException`, `AccessDeniedException`), make delete report absence
consistently, and provide the REST mapping as REST's own concern so other frontends map the same vocabulary.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Owner-approved as a prerequisite to TASK-448. Keep service error semantics frontend-neutral and move REST status/problem mapping out of `prefab-core` with the REST runtime. Preserve existing HTTP responses; document and test delete-on-absent behavior as part of this prerequisite. Delete-on-absent now raises `NotFoundException`; the REST frontend maps the shared not-found, conflict, bad-request, and constraint-violation exceptions to the existing HTTP status vocabulary. The exception vocabulary is reflected in the reference docs, cheat sheet, and troubleshooting guide. Focused REST handler and generated-delete tests pass; end-to-end showcase response compatibility remains to be verified.
<!-- SECTION:NOTES:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The error vocabulary is documented in the reference docs and used consistently by generated services
- [ ] #2 Deleting an absent aggregate has defined behaviour at service level; REST responses stay compatible
- [ ] #3 REST problem responses are unchanged; the mapping can be reused by other frontends' tests
- [ ] #4 Cheat sheet and troubleshooting guide reflect the vocabulary
<!-- AC:END -->
