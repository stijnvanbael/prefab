---
id: TASK-468
title: Opt-in staged builders that make missing required fields a compile error
status: To Do
assignee: []
created_date: '2026-12-05 09:00'
labels:
  - annotation-processor
  - avro-processor
  - builder
  - codegen
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Adding a required field to an AVSC file does not break callers that construct the generated record through its
`Builder`. Every setter is optional, so the caller compiles unchanged and `build()` fails at runtime with a
`NullPointerException` from the compact constructor's `Objects.requireNonNull` (TASK-257). A required primitive
(`int`, `long`, `boolean`...) is worse: the constructor does not check it, so the builder field keeps its Java default
and the record is silently built with `0` or `false`.

Add an opt-in **staged builder** mode that turns a missing required field into a compile error. Opt-in during 1.x,
because changing the shape of the generated builder is a breaking change to the public generated API
(`decision-020`, versioning policy in `CHANGELOG.md`). Making it the default is a separate decision for the next major
release and goes through a deprecation first.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 An annotation-processor option (proposed name `prefab.builder.staged`, default `false`) enables staged builders; with the default, generated builders are byte-for-byte unchanged
- [ ] #2 A field is *required* when it is not `@Nullable` and has no builder default (AVSC `"default"`); primitives are required unless they have a default
- [ ] #3 With staging on, `builder()` returns a step type that exposes only the first required setter; each required setter returns the next step; the last one returns the stage that has the optional setters, list adders and `build()`
- [ ] #4 Required setters must be called in declaration order (schema order for AVSC); adding a required field to an AVSC makes every existing call site that does not set it fail to compile
- [ ] #5 A record without required fields keeps the plain builder (`builder()` returns it directly)
- [ ] #6 The staged builder honours `prefab.builder.setterPrefix`, list adders, and AVSC defaults exactly like the plain builder
- [ ] #7 `toBuilder()` returns the final stage, because every component already has a value
- [ ] #8 Generated `MotherBuilder` classes keep working without staging: they pre-populate every field and still expose `build()`, `Consumer` overloads and `withoutX()`/`emptyX()` helpers
- [ ] #9 Applies to every generated record builder produced by `BuilderWriter`: AVSC top-level and nested records, union branches, event snapshots, REST request/response records, standalone builders (decide per kind and document any exclusion)
- [ ] #10 Tests: `BuilderWriterTest` and `AvscPluginTest` cover required/optional/nullable/default/primitive/list fields, and a compile-failure test proves a call site that omits a newly added required field does not compile
- [ ] #11 Reference docs in `backlog/docs/` (`generated-artefacts.md` "Copying generated records", processor option list) describe the option and its ordering constraint
- [ ] #12 Cheat sheet entry and recipe for the affected intent are updated, and a benchmark task in `benchmark/tasks/` exercises the staged builder (`backlog/docs/benchmark.md`, "Adding a task")
- [ ] #13 `CHANGELOG.md` lists the new option under features; no breaking-change entry is needed while it is opt-in
- [ ] #14 The per-project agent context file still describes the generated builder correctly (`generated-artefacts.md` §6.12)
- [ ] #15 ADR in `backlog/decisions/` records the decision and the criteria for making staged builders the default in the next major release
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Analysis

### Cause

- `BuilderWriter.enrichBuilderClass` emits one optional `withX` setter per component, and `build()` calls the
  canonical constructor. Nothing in the type system distinguishes required from optional components.
- `AvscEventWriter.buildCompactConstructor` adds `Objects.requireNonNull` for every non-primitive field that is not
  `@Nullable`. The failure is therefore deferred to `build()`.
- Primitive components have no null check and the builder field is uninitialised unless `fieldDefaults` has an
  entry (TASK-228), so an unset `int` becomes `0` silently.
- `BuilderWriter` already receives the information needed to classify a field: `@Nullable` on the `ParameterSpec`
  (note `strippedParams` removes annotations, so the classification has to happen before stripping or be passed
  in explicitly) and the `fieldDefaults` map.

### Options considered

1. **Staged builder** (chosen): required fields become steps. Compile-time safety with named setters. Cost: fixed
   order for required setters and a different builder shape.
2. Required fields as arguments to `builder(...)`: simple, but same-typed positional arguments can be swapped
   silently and it conflicts with the 3-parameter limit for larger records.
3. Canonical constructor in client code: already works, no change needed, but no named setters.
4. Call-site analysis (Error Prone check or `javac` tree scanner): keeps the API, but heavy, fragile and not
   uniformly supported by IDEs.

Java cannot express "any order" typestate without a number of types exponential in the required fields, so a fixed
declaration order is the accepted trade-off.

### Design sketch

- New `BuilderWriter` mode selected by the processor option, read in `PrefabContext` next to
  `prefab.builder.setterPrefix`.
- Existing builder: `Builder<SELF extends Builder<SELF>>` with `self()`. Keep it as the final stage so
  `MotherBuilder extends Builder<...>` and `toBuilder()` continue to work. Generate one small step interface or
  class per required field in front of it; each step's setter returns the next step, and the last returns
  `Builder<?>`.
- Steps must not leak a way to call `build()` early. The step types are nested in the record next to `Builder`.
- `BuilderWriter.toBuilder()` returns `Builder<?>`, unchanged.
- Mother builders: `MotherWriter` extends `Builder`, so it is unaffected as long as the initial step is only reached
  through the record's static `builder()`.

### Open questions to settle in the ADR

- Whether the standalone builders for hand-written `@Event` records and REST request records are in scope in the
  first iteration, or only AVSC and generated records.
- Whether `builder()` should keep its current return type in staged mode and offer `Record.stagedBuilder()`, or
  change `builder()` itself. Changing it is simpler for users but means a single option flips the whole project.
- Whether a per-type override is wanted (for example via an attribute on `@Event`/`@AvroSchema`) in addition to the
  global option.
- Criteria for flipping the default in 2.0: migration recipe in `prefab-rewrite`, benchmark results, user feedback.

### Files likely to change

- `annotation-processor/.../BuilderWriter.java`, `PrefabContext.java`, `PrefabProcessor.java` (option)
- `avro-processor/.../AvscEventWriter.java` (pass required-field information; `strippedParams` drops annotations)
- `annotation-processor/.../mother/MotherWriter.java` (verify only)
- Tests: `BuilderWriterTest`, `AvscPluginTest`, a compile-failure fixture
- Docs: `backlog/docs/generated-artefacts.md`, cheat sheet, `backlog/docs/recipes/`, `benchmark/tasks/`,
  `CHANGELOG.md`, `backlog/decisions/`
<!-- SECTION:PLAN:END -->
