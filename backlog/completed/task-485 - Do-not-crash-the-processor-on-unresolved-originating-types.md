---
id: TASK-485
title: Do not crash the processor on unresolved originating types
status: Done
assignee: []
created_date: '2026-12-07 10:00'
labels:
  - annotation-processor
  - bug
dependencies: []
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Reported from IntelliJ (not reproducible with Maven):

```
java: [Prefab] Internal error in the Prefab annotation processor: java.lang.NullPointerException:
Cannot read field "classfile" because the return value of "com.sun.tools.javac.code.Symbol.enclClass()" is null
```

### Analysis

`TestJavaFileWriter.sourcePath` resolves the source file of a `TypeElement` with `Elements.getFileObjectOf`. For the
element of an unresolved type (`TypeKind.ERROR`, e.g. a class that is not compiled yet or whose source has an error),
javac's `JavacElements.getFileObjectOf` calls `Symbol.enclClass()`, which returns `null` for an error class symbol (its
type tag is `ERROR`, not `CLASS`, so the owner walk ends at the root), and then reads `.classfile`: a
`NullPointerException`. Reproduced with a stand-alone processor on JDK 21 (`class A { Missing m; }`).

An IDE compiles in a different order than Maven and hits unresolved types (a type generated in a later round, or a
sibling with an error) that a clean Maven build has resolved by then. Such an element reaches `sourcePath` as a
root element (`IncrementalBuildState.observe`), as an originating element (`TestJavaFileWriter.getRootPath`,
`IncrementalBuildState.record`; for example the subtypes of a polymorphic REST request) or both.

Fix: `sourcePath` treats an element whose type is `TypeKind.ERROR` as having no source file.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 `TestJavaFileWriter.sourcePath` returns empty for the element of an unresolved type instead of throwing
- [x] #2 A regression test compiles a source that references a missing type and reaches the same code path
- [x] #3 The changelog lists the fix
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 Acceptance criteria are covered by tests
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

- `TestJavaFileWriter.sourcePath` returns `Optional.empty()` when `element.asType().getKind() == TypeKind.ERROR`, before
  calling `Elements.getFileObjectOf`. Every caller (`IncrementalBuildState.observe` and `record`,
  `TestJavaFileWriter.getRootPath`) already handles an empty result.
- Regression test `TestJavaFileWriterTest.sourcePathOfAnUnresolvedTypeIsEmptyInsteadOfFailing` compiles `class Order {
  Missing missing; }` with a probe processor; it failed with the reported NPE before the fix.
- Not reproduced end to end in IntelliJ: the exact unresolved type there is unknown (a type generated in a later round
  or a sibling with an error). The javac behaviour behind the message is reproduced and fixed at its only call site.
- No cheat sheet, recipe or benchmark update: no public behaviour changed (internal bug fix, changelog entry added).
