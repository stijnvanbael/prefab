---
id: TASK-500
title: Inherit field constraints on create and update parameters
status: Done
assignee: []
created_date: '2026-12-07 12:00'
updated_date: '2026-12-14 12:00'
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
- [x] #1 An ADR records the chosen behaviour and its compatibility impact
- [x] #2 A create or update parameter that maps to a component and declares no constraint is validated with the component's constraints and `@Decimal` (or warned about, per the ADR)
- [x] #3 A parameter that declares its own constraints keeps only those
- [x] #4 The showcase drops the repeated annotations where the ADR allows, with unchanged request validation tests
- [x] #5 The annotation reference, `@Decimal` Javadoc, cheat sheet and recipes describe the rule, and a benchmark task covers it
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Decision (decision-034):** option (a), inherit by default with a compile `NOTE` per inherited constraint, plus the
opt-out `-Aprefab.validation.inheritFieldConstraints=false`. The rule only rejects values the aggregate field already
declares invalid, so it fits decision-027's "cannot break a correct application"; (b) would keep the defect and the
repetition in the guidance for all of 1.x, (c) still makes everybody write the copy.

**Implementation:** `InheritedConstraints` (annotation-processor) finds the field of the declaring type with the same
name and type (`Types.isSameType`) and returns its `jakarta.validation.constraints.*` annotations and `@Decimal`,
unless the parameter declares one itself. `@Nullable` parameters skip `@NotNull`/`@NotBlank`/`@NotEmpty`.
`RequestParameterBuilder` applies it to the request record (so the default `@Size(max = 255)` and the `@Digits` from
`@Decimal` follow the inherited declaration) and `OperationFactory` to the constraints the other frontends receive.
Notes are deduplicated per processing environment because the request writers ask for the same parameter repeatedly.

**Tests:** `RestWriterTest` (inherit, own constraint wins, `@Nullable`, type mismatch, one note, opt-out), showcase
`ProductValidationIntegrationTest` unchanged and green after `Product` and `Category` dropped their repeated
annotations; benchmark task `rest-inherited-constraints` validates (reference passes, starter fails).

**Docs:** annotation reference (new "Inherited field constraints", `@Decimal`), configuration reference, cheat sheet,
new recipe `validate-create-and-update-requests`, `decimal-fields` and `aggregate-rest-crud` recipes, `@Decimal`
Javadoc, changelog (New Features, with the behaviour note and opt-out; not a breaking-change entry, so no upgrade
recipe needed). Generated agent context: unchanged, nothing generated changes shape.

**Not run locally:** `prefab-thymeleaf` and `prefab-rest` tests (dependencies not resolvable offline in this
environment); CI covers them. Validation of the request record in the service layer remains TASK-425.
<!-- SECTION:NOTES:END -->
