---
id: TASK-551
title: Pin patched transitive libraries in the parent pom
status: Done
assignee: []
created_date: '2026-12-11 18:40'
updated_date: '2026-12-11 18:40'
labels:
  - ci
  - security
  - build
milestone: m-14
dependencies: []
references:
  - backlog/tasks/task-526 - Publish-an-SBOM-and-scan-dependencies-for-vulnerabilities.md
  - pom.xml
  - bom/pom.xml
  - api-boundary/src/test/java/be/appify/prefab/apiboundary/BomTest.java
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
The fix for the open Dependabot alerts on `guava`, `snappy-java` and `lz4-java` (#416) only added version ranges
(`[33.7.2,)`) to `bom/pom.xml`. The alerts are raised on the modules of this repository (`kafka`, `test`, `rewrite`,
the examples, ...), none of which imports the BOM, so 100 alerts stayed open and every weekly Dependabot security job
failed with `security_update_dependency_not_found`: the three libraries are only transitive (through `kafka-clients`,
`compile-testing`, OpenRewrite), and Dependabot raises an update only for a dependency a pom declares.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Every module of the reactor resolves a patched `guava`, `snappy-java` and `lz4-java`
- [x] #2 The libraries are declared with a fixed version in the parent, where Dependabot can update them
- [x] #3 The BOM pins the same fixed versions for applications, not a range, and a test keeps both in step
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
The root `pom.xml` manages the three libraries through `guava.version`, `snappy-java.version` and `lz4-java.version`
(`33.8.0-jre`, `1.1.10.12`, `1.15.0`, all past the patched versions of the advisories); every module inherits it,
including the `annotation-processor` where `guava` resolved to 32.0.1-jre. `bom/pom.xml` has no parent, so it repeats
the same properties and pins them instead of a range: a range makes a build non-reproducible and cannot be bumped by
Dependabot. `BomTest.pinsPatchedLibrariesToTheSameFixedVersionAsTheParent` fails when the two drift or a property
becomes a range.

The alerts close by themselves once the dependency submission of `main` reports the new versions.
<!-- SECTION:NOTES:END -->
