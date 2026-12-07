---
id: TASK-500
title: Inherit field constraints on create and update parameters
status: To Do
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - validation
  - developer-experience
  - annotation-processor
milestone: m-14
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Constraints are declared once per *place*, not once per field. In the showcase `Product`, `@NotBlank @Size(max = 255)`
on `name` and `@NotNull @Positive @Decimal(precision = 12, scale = 2)` on `price` are each written three times: on the
record component, on the `@Create` constructor parameter and on the `@Update` method parameter. `@Decimal`'s Javadoc
asks for exactly that. Forgetting one copy is silent: the generated request then accepts values the aggregate rejects,
or that the column cannot hold, and the error surfaces as a 500 from the database instead of a 400.

Let a `@Create` / `@Update` parameter that maps to an aggregate component (same name and type) inherit the component's
Jakarta constraints and `@Decimal` when it declares none of its own. A parameter that declares any constraint keeps
exactly what it declares, so deliberate differences stay possible (the showcase `description` is `@Text` on the record
and `@Size(max = MAX_DESCRIPTION_LENGTH)` on the parameters).

**Decision needed (ADR).** Inheriting by default changes behaviour in a minor release: a parameter that has no
constraint today would start rejecting requests with 400. Compare: (a) on by default, with a compile `NOTE` per
inherited constraint; (b) opt-in processor option in 1.x, default in 2.0; (c) only a hand-written-code check that warns
when a parameter lacks a constraint its field has. Coordinate with TASK-425 (validation in generated services), which
decides where the request record is validated.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An ADR records the chosen behaviour and its compatibility impact
- [ ] #2 A create or update parameter that maps to a component and declares no constraint is validated with the component's constraints and `@Decimal` (or warned about, per the ADR)
- [ ] #3 A parameter that declares its own constraints keeps only those
- [ ] #4 The showcase drops the repeated annotations where the ADR allows, with unchanged request validation tests
- [ ] #5 The annotation reference, `@Decimal` Javadoc, cheat sheet and recipes describe the rule, and a benchmark task covers it
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
