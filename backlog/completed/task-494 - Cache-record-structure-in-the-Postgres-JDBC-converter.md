---
id: TASK-494
title: Cache record structure in the Postgres JDBC converter
status: Done
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - performance
  - postgres
milestone: m-14
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
The Postgres mapping layer inspects records by reflection on every value it reads or writes, without caching:

- `SingleValueRecordSimpleTypeHolder.isSimpleType` calls `getRecordComponents()` (and walks wrapper chains in
  `wrapsMultiFieldRecord`) for every type the base holder does not know, which includes every aggregate and every
  multi-field value object, each time Spring Data asks.
- `PrefabMappingJdbcConverter.isSingleFieldRecord` / `isUnwrappableSingleFieldRecord` run on each read and write
  (lines ~123-188, 490-523), `writeUnwrappedRecord` calls `getRecordComponents()[0].getAccessor().invoke(...)`, and
  `constructSingleFieldRecord` / `instantiateRecord` look up `getDeclaredConstructor(...)` per value.
- `reconstructWithChildren` rebuilds the component array, the parameter-type array and looks up the canonical
  constructor for every aggregate loaded with children.
- `PrefabPersistentEntity` and `PrefabJdbcArrayColumns` repeat the same lookups.

`Class.getRecordComponents()` is not cached by the JDK: it re-reads the record attribute and allocates new arrays on
every call. Every `Reference<T>` and every single-value record goes through these paths, so the cost scales with rows
times columns.

Compute a record's shape once (components, accessor and canonical-constructor `MethodHandle`s, single-value unwrap
chain, "wraps a multi-field record") and keep it in a `ClassValue`. Measure before and after with the runtime benchmark
of TASK-497 if it exists by then, otherwise with a focused JMH benchmark of reading and writing an aggregate with
references and single-value records.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Record components, accessors, canonical constructors and the single-value classification are computed once per class and reused
- [x] #2 Existing Postgres persistence tests pass unchanged
- [x] #3 A benchmark shows the read and write cost of an aggregate with references and single-value records before and after, recorded in the implementation notes
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

The record structure now lives in one package-private `RecordShape`, computed once per class in a `ClassValue`
(unloaded with the class). It holds the components, the single-field / unwrappable / "wraps a multi-field record"
classification, and accessor and canonical-constructor `MethodHandle`s. The handles are resolved on first use, because
the mapping context classifies every type it meets, including records the converter never instantiates and that may not
be accessible from the converter's package. `PrefabMappingJdbcConverter`, `SingleValueRecordSimpleTypeHolder`,
`PrefabPersistentEntity`, `PrefabJdbcArrayColumns` and `PrefabJdbcPersistentProperty` read the shape instead of calling
`getRecordComponents()` / `getDeclaredConstructor(...)`; the static `wrapsMultiFieldRecord` helper moved into the shape.
A failing accessor or constructor now surfaces as an `IllegalStateException` whose cause is the original exception
(previously an `InvocationTargetException`). No public behaviour changed, so the cheat sheet, recipes, benchmark tasks and
upgrade recipes need no update.

Measurement: TASK-497 does not exist yet, so a throwaway timing harness (not committed; no JMH on the build) ran 400k
rounds of 9 operations per run through the real converter on JDK 25: `writeValue` and `readValue` for a `Reference<T>`
and two single-value records, plus `isSimpleType` for an aggregate, a single-value record and `Reference`.
After a warm-up, steady state was about 21.6 us per round before (21.3-22.2) and about 0.55 us after (0.51-0.59),
roughly 40 times faster. The harness does not cover `reconstructWithChildren`, which needs a database; it now does
one `ClassValue` read and one `MethodHandle` call instead of rebuilding the component and parameter-type arrays.
Re-measure it with the JMH module of TASK-497 once that exists.

Verification: `RecordShapeTest` (10 cases), the 71 existing `postgres` module tests, and the 200 `examples/showcase`
tests, whose integration tests persist aggregates with references, single-value records and children in a real
PostgreSQL container, all pass unchanged.
