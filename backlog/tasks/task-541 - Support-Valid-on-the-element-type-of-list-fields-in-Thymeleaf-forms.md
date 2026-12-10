---
id: TASK-541
title: Support @Valid on the element type of list fields in Thymeleaf forms
status: To Do
assignee: []
created_date: '2026-12-10 18:00'
labels:
  - thymeleaf
  - validation
milestone: m-14
dependencies: []
references:
  - backlog/tasks/task-535 - Silence-expected-errors-and-configuration-dumps-in-test-logs.md
priority: low
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found while silencing the test logs (TASK-535). Hibernate Validator (HV000271) warns that `@Valid` on a container such
as `@Valid List<Room> rooms` is deprecated and that the annotation belongs on the type argument: `List<@Valid Room>`.

The Thymeleaf form screens only follow the nested rows of the deprecated form. With `List<@Valid Room> rooms` in the
`Booking` fixture and in `FormErrorsTest`, `FormScreenTest.lineUpTheErrorsOfNestedFieldsAndRowsWithTheirInputs` no
longer finds the links `#field-rooms-0-number` and `#field-rooms-0-beds`. Applications that follow the validator's
advice therefore lose the row errors on the form, and applications that keep the old form get a warning at start-up.

Make the form model, the generated request records and the error summary treat both forms the same, then change the
fixtures to the recommended form and remove the logger line for `CascadingMetaDataBuilder` from
`.mvn/test-logging/logback-test.xml`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A list field declared as `List<@Valid Row>` gets the same row inputs, row errors and error links as `@Valid List<Row>`
- [ ] #2 The `Booking` fixture and `FormErrorsTest` use `List<@Valid Row>` and no HV000271 warning appears in the test log
- [ ] #3 The recipes and reference docs show the form the validator recommends
<!-- AC:END -->
