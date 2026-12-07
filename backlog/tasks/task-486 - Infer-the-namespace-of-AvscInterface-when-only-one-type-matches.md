---
id: TASK-486
title: Infer the namespace of @AvscInterface when only one type matches
status: To Do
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

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `@AvscInterface(type = ..., name = "x")` without a namespace maps to the only named type called `x` in the contract's schemas, whatever its namespace
- [ ] #2 A type that has no namespace is still matched by a blank namespace, and an explicit namespace still matches exactly; existing contracts compile unchanged
- [ ] #3 When several named types share the simple name, compilation fails with a diagnostic on the contract that lists the candidate full names and tells the user to set `namespace`
- [ ] #4 The behaviour when no type matches is decided and tested (error or warning naming the annotation, `name` and namespace), not left silent
- [ ] #5 Records, enums and nested records across several AVSC files of one contract are all covered by processor tests (inferred, ambiguous, no match, explicit namespace)
- [ ] #6 Annotation Javadoc, annotation reference, feature guide and extension points are updated; cheat sheet, recipe and benchmark are updated or the pull request says why not
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
