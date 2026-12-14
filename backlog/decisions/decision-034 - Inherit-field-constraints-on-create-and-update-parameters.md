---
id: decision-034
title: Inherit field constraints on create and update parameters
date: '2026-12-14'
status: accepted
related_tasks:
  - TASK-500
  - TASK-425
---

## Context

Constraints are declared once per *place*: the aggregate component, the `@Create` constructor parameter and each
`@Update` method parameter all repeat `@NotBlank @Size(max = 255)` or `@NotNull @Positive @Decimal(...)`. Only the
parameters are validated, because the generated request record is built from them. A forgotten copy is silent: the
request accepts a value the aggregate field declares invalid, or that the column cannot hold, and the failure
surfaces as a `500` from the database instead of a `400`. AI agents copy the showcase, so the triplication spreads.

The options were:

- **(a)** inherit by default and report a compile `NOTE` per inherited constraint;
- **(b)** inherit only with a processor option in 1.x and make it the default in 2.0;
- **(c)** only warn in the hand-written code checks when a parameter lacks a constraint its field has.

## Decision

Option **(a)**, with an opt-out.

- A `@Create` / `@Update` parameter that maps to a component of the declaring type (same name, same type) and
  declares **no constraint** inherits the component's Jakarta constraints (`jakarta.validation.constraints.*`) and
  `@Decimal`. The generated request record carries them, so every frontend validates them, and the default `@Size(max
  = 255)` and the `@Digits` derived from `@Decimal` follow the inherited declaration.
- A parameter that declares **any** constraint (or `@Decimal`) keeps exactly what it declares. Deliberate differences
  stay possible: the showcase `description` is unbounded on the record and `@Size(max = ...)` on the parameters.
- A `@Nullable` parameter makes its own statement about presence: it does not inherit `@NotNull`, `@NotBlank` or
  `@NotEmpty`. Other constraints (`@Size`, `@Pattern`, ...) still apply to a value that is present.
- The processor reports one `NOTE` per inherited constraint, naming the parameter and the way to override.
- `-Aprefab.validation.inheritFieldConstraints=false` restores the earlier behaviour for a project.

Why on by default within 1.x (compare decision-027): the new rule rejects only values that the aggregate's own
declaration already marks invalid. An application that relied on the lenient parameter either depended on that value
reaching the database (and failed there with a `500`) or has a constraint on the field that its domain code
contradicts. Option (b) would leave the defect, and the agent-facing guidance that teaches the repetition, in place
for the whole of 1.x; option (c) reports the gap but still makes every developer write the copy.

## Consequences

- An application whose parameter lacks a constraint its field has starts answering `400` for values that violate it.
  The changelog lists this as a behaviour change with the opt-out; there is no source rewrite, so it is
  `Not automated`.
- The showcase, cheat sheet, recipes and the benchmark teach "declare the constraint on the field; repeat it on a
  parameter only to differ".
- Validation of the request record in the service layer stays with TASK-425; inheritance only decides which
  constraints the record carries.
- Constraints on a record component are still not applied to the aggregate itself.
