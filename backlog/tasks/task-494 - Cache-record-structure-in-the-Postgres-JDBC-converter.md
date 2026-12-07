---
id: TASK-494
title: Cache record structure in the Postgres JDBC converter
status: To Do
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
- [ ] #1 Record components, accessors, canonical constructors and the single-value classification are computed once per class and reused
- [ ] #2 Existing Postgres persistence tests pass unchanged
- [ ] #3 A benchmark shows the read and write cost of an aggregate with references and single-value records before and after, recorded in the implementation notes
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
