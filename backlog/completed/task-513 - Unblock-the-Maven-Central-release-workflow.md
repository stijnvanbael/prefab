---
id: TASK-513
title: Unblock the Maven Central release workflow
status: Done
assignee: []
created_date: '2026-12-09'
labels: [release, devops]
dependencies: []
---

## Description

The release script scans unrelated prototype and template POMs for snapshots, and
compiles the publisher into `target` before Maven deletes it during `clean`.
The standalone REST integration fixture also has its own snapshot version and
must not be deployed by Maven's default deploy goal.

## Acceptance Criteria

<!-- AC:BEGIN -->
- [x] #1 Intentional fixture, prototype, and template versions do not block release staging; other tracked build POM snapshots still fail before staging.
- [x] #2 Bundle verification and upload use publisher classes compiled after Maven clean, while confirmation can still run without rebuilding.
- [x] #3 The standalone REST fixture remains in the reactor but is never deployed.
- [x] #4 Both version bumps cover same-version Prefab modules, including the standalone BOM.
<!-- AC:END -->

## Implementation Notes

The release and development bumps select all same-version `be.appify.prefab` artifacts and update the separate
`prefab.version` properties. A disposable copy of the reactor POMs verified both transitions with Maven, including
the BOM and the REST fixture's Prefab dependency version. The release-flow test simulates Maven cleaning `target`
and checks that a stale BOM blocks staging. This changes release automation only, not Prefab's public behavior.

The CI fixture build uses Maven's `-am` selection, which does not see dependencies declared only in
`annotationProcessorPaths`. Declare the processor as a provided project dependency so Maven builds it from
the same checkout, and exclude it from Spring Boot repackaging so it stays out of the fixture's runtime.

The next CI execution reached application startup: Flyway had already created `item` with the generated migration
when Spring's SQL initializer ran the fixture's handwritten `schema.sql` and failed with "relation already exists".
Removed the duplicate script and forced SQL initialization; the fixture now relies on Prefab's generated Flyway
migration. The packaged-application test asserts that the migration is present and the duplicate script is absent.
