---
id: TASK-420
title: Display metadata and internationalization for generated UIs
status: To Do
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-29 12:00'
labels:
  - frontend
  - thymeleaf
  - i18n
milestone: m-9
dependencies:
  - TASK-414
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Generated screens need more than field names: human-readable labels, a display field for referenced aggregates, field
order, fields hidden from screens, help texts and enum labels, in several languages. Define where this metadata comes
from (message bundles by convention first, annotations only where a convention cannot work) so it can also serve MCP
tool descriptions and GraphQL documentation. Relates to TASK-042 (hiding fields from responses) and `@Doc`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Labels, help texts and enum labels resolve from message bundles by a documented key convention, with readable defaults derived from names
- [ ] #2 The display field of a referenced aggregate can be declared and is used in lists, details and pickers
- [ ] #3 Field order and visibility on screens can be configured without changing the aggregate's REST contract
- [ ] #4 Screens render in the request locale; dates and numbers are formatted per locale
- [ ] #5 Missing translations are detectable in a test
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
This task owns the metadata work identified by [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md). Keep metadata presentation-only and usable by future frontends; it must not alter REST response shape. Prefer message-bundle conventions and readable humanized defaults; use existing `@Doc` descriptions as help text and add an annotation only when a convention cannot express the requirement. Keep screen-only visibility distinct from `@Omit`. Default field order is record component order. Resolve a reference display field from explicit metadata first, then an unambiguous `name`, `title` or `label` convention; report absent/ambiguous choices rather than silently rendering IDs. Finalize bundle keys and fallback precedence here before implementing the public contract.
<!-- SECTION:NOTES:END -->
