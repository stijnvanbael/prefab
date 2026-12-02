---
id: task-061
title: Configurable precision and scale for decimal fields, and BigInteger support
status: To Do
assignee: []
created_date: '2025-12-26 14:34'
updated_date: '2026-12-02 09:00'
labels:
  - feature
  - persistence
milestone: m-11
dependencies: []
priority: medium
ordinal: 231.93359375
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
The migration generator maps `BigDecimal` (and also `Double` and `Float`) to `DECIMAL(19,4)` regardless of the domain.
Amounts with more decimals are silently rounded, and `BigInteger` has no mapping. `@Decimal(precision, scale)` already
exists but only carries Avro metadata. Use one declaration for both, and add `BigInteger`. Relates to TASK-177 (Money
and Quantity types).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `@Decimal(precision, scale)` on a `BigDecimal` field sets the column type and the Avro logical type; a change produces a migration
- [ ] #2 `Double` and `Float` map to floating-point column types, with a documented migration path for existing applications
- [ ] #3 `BigInteger` is supported in persistence, REST, JSON and Avro events, filters and mothers
- [ ] #4 Values that exceed the declared precision are rejected by validation instead of being rounded silently
- [ ] #5 built-in-types.md and the annotation reference are updated
<!-- AC:END -->
