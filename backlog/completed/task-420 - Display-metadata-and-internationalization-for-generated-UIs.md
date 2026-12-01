---
id: TASK-420
title: Display metadata and internationalization for generated UIs
status: Done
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
- [x] #1 Labels, help texts and enum labels resolve from message bundles by a documented key convention, with readable defaults derived from names
- [x] #2 The display field of a referenced aggregate can be declared and is used in lists, details and pickers
- [x] #3 Field order and visibility on screens can be configured without changing the aggregate's REST contract
- [x] #4 Screens render in the request locale; dates and numbers are formatted per locale
- [x] #5 Missing translations are detectable in a test
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
This task owns the metadata work identified by [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md). Keep metadata presentation-only and usable by future frontends; it must not alter REST response shape. Prefer message-bundle conventions and readable humanized defaults; use existing `@Doc` descriptions as help text and add an annotation only when a convention cannot express the requirement. Keep screen-only visibility distinct from `@Omit`. Default field order is record component order. Resolve a reference display field from explicit metadata first, then an unambiguous `name`, `title` or `label` convention; report absent/ambiguous choices rather than silently rendering IDs. Finalize bundle keys and fallback precedence here before implementing the public contract.

Implementation plan: use `messages*.properties` with keys `prefab.<fully-qualified-type>.<field>.label`,
`prefab.<fully-qualified-type>.<field>.help`, and
`prefab.enum.<fully-qualified-enum>.<CONSTANT>.label`; screen titles use `prefab.<fully-qualified-type>.title` and
boolean values use `prefab.boolean.true` / `.false`. Unresolved labels use `Screens.humanize`, and help falls back
to `@Doc`. With Spring Boot's default message source, applications need a base `messages.properties` even when
translations are only in locale-specific bundles. Use `@ScreenField(order, hidden)` only for screen ordering/visibility
and `@DisplayField` only when a
referenced aggregate's display property is not unambiguously named `name`, `title` or `label`. Screen metadata is
presentation-only. Request locale drives message lookup and locale-aware formatting. Missing keys will be exposed
through a metadata manifest/helper for deterministic test coverage.
Implementation: generated screen metadata now uses message keys for titles, labels, help, enum choices and booleans,
with humanized fallbacks. `@DisplayField` selects reference-picker labels, while `@ScreenField` configures only
screen ordering and visibility. Request locale drives message lookup and date/number formatting; forms retain ISO
input values, and the REST response contract is unchanged. The manifest/helper exposes deterministic missing-key
checks. Updated reference docs, the agent cheat sheet, recipes, and the Thymeleaf list/detail benchmark.

Verification: the Thymeleaf/dependency suite passed (205 tests), and the documentation/benchmark workspace tests
passed (5 tests). The benchmark's container-backed hidden acceptance test was not run locally because it may start
the disallowed `postgres:18.6-alpine` image; no disallowed container image was started.
<!-- SECTION:NOTES:END -->
