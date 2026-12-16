---
id: TASK-486
title: Infer the namespace of @AvscInterface when only one type matches
status: Done
assignee: []
created_date: '2026-12-07 09:00'
updated_date: '2026-12-07 12:00'
labels:
  - avro
  - processor
milestone: m-14
dependencies: []
priority: low
type: feature
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`@AvscInterface` matches a generated AVSC record or enum on the original Avro `namespace` **and** `name`
(`AvscPlugin.avroTypeKey(namespace, name)`; `AvscEventWriter.avroTypeKey(schema)` on the other side). `namespace()`
defaults to `""`, which currently means "the type has no namespace". Most contracts reference one or a few schemas
whose names are unique, so the namespace is pure repetition of what the AVSC file already says:

```java
@AvscInterface(type = LifecycleEvent.class, namespace = "intern.events.lifecycle.v1", name = "lifecycleStarted")
@AvscInterface(type = LifecycleEvent.class, namespace = "intern.events.lifecycle.v1", name = "lifecycleStopped")
```

When the namespace is left out and exactly one named type (record or enum, including nested ones) in the schemas of the
contract has that name, use it. `@AvscInterface(type = LifecycleEvent.class, name = "lifecycleStarted")` then works.

## Analysis

- **Where it is resolved today.** `AvscPlugin.buildInterfaceImplementations` builds a `Map<avroTypeKey, List<ClassName>>`
  *before* any schema is parsed, and `AvscEventWriter.interfaceImplementationsFor(schema, ...)` looks it up per schema
  with `namespace.name`. Inference therefore cannot happen in `buildInterfaceImplementations`; it needs the named types
  of **all** schemas of the contract first. `AvscPlugin` currently parses and writes one definition at a time, so add a
  pre-pass that collects the named types of every definition (`AvscRecordRegistry` and `AvscEventWriter` already walk
  records, nested records and enums by `getFullName()`), then resolve the annotations against that set.
- **Default value ambiguity.** `""` cannot tell "no namespace" from "not specified". Resolve in this order: (1) an
  explicit non-blank namespace matches exactly, as today; (2) a blank namespace first matches a type that really has no
  namespace; (3) otherwise, if exactly one named type has that simple `name`, use it; (4) several candidates: fail with a
  diagnostic listing the full names ("specify namespace = ... to choose between ..."); (5) no candidate: see below.
  Keeping step 2 before step 3 keeps every existing contract compiling unchanged, so this is not a breaking change and
  needs no rewrite recipe.
- **No match today is silent.** An `@AvscInterface` whose key matches nothing is ignored without a diagnostic, which
  is how a typo in `name` or `namespace` goes unnoticed. Decide whether to make "matches no type" an error now that the
  candidate set is known. If that breaks existing contracts, ship it as a warning and say so in the changelog.
- **Scope of "candidate".** Only types generated from the `@Avsc` of the annotated contract count, not the types of
  other contracts in the same compilation. Enums and nested records are candidates, as they are mapped today (see
  `InterfaceImplementationAvsc` and `AvscPluginTest` around the `interfaceimplementation` fixtures).
- **Names are matched on the Avro name, not the Java name.** Keep it that way (`lifecycleStarted`, not
  `LifecycleStarted`), as documented on the annotation.

## Documentation to update (public behaviour changes)

`@AvscInterface` Javadoc and `Avsc` Javadoc example, `backlog/docs/annotation-reference.md` (attribute table and
example), `backlog/docs/feature-guides.md` and `backlog/docs/extension-points.md` where `@AvscInterface` is shown.
Check the cheat sheet, recipes and the `benchmark/tasks/avro-avsc-contract` task: if they mention `@AvscInterface`,
simplify the examples and keep the benchmark task meaningful; if they do not, say so in the pull request.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
- `AvscPlugin` now parses all schemas of a contract first (`parseSchemas`), collects their named types
  (`AvscNamedTypes`, shared with `AvscEventWriter` and `AvscRecordRegistry`, which had two copies) and resolves the
  `@AvscInterface` declarations with the new `AvscInterfaceResolver` into full-name keys. `AvscEventWriter` is unchanged
  in how it looks up (full name of the schema), so only the resolution moved.
- Resolution order as analysed: explicit namespace exact; blank namespace first a type without namespace, then the only
  type with that name; several candidates is an `ERROR` on the contract listing the full names; no candidate is a
  `WARNING` naming the annotation, `name` and `namespace`, with a `NameSuggestions` hint (for a wrong namespace, the
  types that share the name are suggested).
- **No match is a warning**, not an error, so a contract that carries a stale mapping keeps compiling. TASK-555 turns it
  into an error with suggestions. The warning is skipped when a schema file of the contract could not be read, because the
  parse error is already reported and the missing schema would produce a misleading second message.
- Same-named types in different namespaces would also generate two Java types with the same capitalised name in the
  contract package, so such contracts cannot compile today anyway; the diagnostic still tells the user to set `namespace`.
- Tests: `AvscInterfaceResolverTest` (order of the rules, warning/error texts) and `AvscInterfaceInferenceTest` with
  fixtures under `event/avsc/interfaceinference` (inferred records, nested records and enums across two files, explicit
  namespace, ambiguous, unmatched name and wrong namespace). The existing `interfaceimplementation` fixture still passes.
- Docs: `AvscInterface` and `Avsc` Javadoc, `annotation-reference.md`, `feature-guides.md`, `extension-points.md`,
  changelog. The cheat sheet, recipes and the `avro-avsc-contract` benchmark task do not mention `@AvscInterface`, so
  they are unchanged.
<!-- SECTION:NOTES:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `@AvscInterface(type = ..., name = "x")` without a namespace maps to the only named type called `x` in the contract's schemas, whatever its namespace
- [x] #2 A type that has no namespace is still matched by a blank namespace, and an explicit namespace still matches exactly; existing contracts compile unchanged
- [x] #3 When several named types share the simple name, compilation fails with a diagnostic on the contract that lists the candidate full names and tells the user to set `namespace`
- [x] #4 The behaviour when no type matches is decided and tested (error or warning naming the annotation, `name` and namespace), not left silent
- [x] #5 Records, enums and nested records across several AVSC files of one contract are all covered by processor tests (inferred, ambiguous, no match, explicit namespace)
- [x] #6 Annotation Javadoc, annotation reference, feature guide and extension points are updated; cheat sheet, recipe and benchmark are updated or the pull request says why not
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
