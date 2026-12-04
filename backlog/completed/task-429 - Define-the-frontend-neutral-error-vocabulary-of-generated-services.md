---
id: TASK-429
title: Define the frontend-neutral error vocabulary of generated services
status: Done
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
Owner-approved as a prerequisite to TASK-448. Service error semantics stay frontend-neutral in `prefab-core`, while REST status/problem mapping is owned by `prefab-rest`. Generated delete now raises `NotFoundException` for an absent aggregate. The vocabulary and delete behavior are documented in built-in types, generated artifacts, the cheat sheet, troubleshooting guide, and upgrade guide. Unit tests verify the reusable exception-handler contract, serialized `{code, message}` responses, and exact statuses; a MockMvc integration test dispatches not-found, conflict, bad-request, and constraint-violation exceptions through Spring Boot's error-handling starter and verifies the compatible HTTP responses. Focused REST/processor tests pass without containers.
<!-- SECTION:NOTES:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The error vocabulary is documented in the reference docs and used consistently by generated services
- [x] #2 Deleting an absent aggregate has defined behaviour at service level; REST responses stay compatible
- [x] #3 REST problem responses are unchanged; the mapping can be reused by other frontends' tests
- [x] #4 Cheat sheet and troubleshooting guide reflect the vocabulary
<!-- AC:END -->
