---
id: TASK-469
title: Check the record, enum and no-new-migration promises of the compatibility policy
status: Done
assignee: []
created_date: '2026-12-05 14:00'
labels:
  - api
  - release
  - testing
milestone: m-11
dependencies:
  - TASK-461
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found while completing TASK-461. The [compatibility policy](../docs/compatibility.md) promises that a minor release
only adds record components next to the previous constructor, only adds enum constants, and generates no new migration
for an unchanged model. Only a reviewer enforces these today; japicmp compares binary compatibility of the API tier but
does not see a changed record constructor set semantically, and nothing replays the migrations of a showcase model
across releases.

Decide which of the promises can be checked cheaply (for example a japicmp rule or ArchUnit test that every API record
keeps its previous canonical constructor, and a test that compiling the showcase against the previous release's
migrations yields no new file) and add those checks, or narrow the policy where a check is not feasible.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Each record, enum and migration promise of the compatibility policy is either checked by the build or the policy says it is reviewed by hand
- [x] #2 A change that adds a record component without keeping the previous constructor fails the build
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Finding: the japicmp check already covers the record and enum promises. A record's canonical constructor and accessors,
and an enum's constants, are members of the previous release, so removing, renaming or retyping one, or adding a
component without keeping the previous canonical constructor, is a binary-incompatible change and fails the build.
The premise that japicmp "does not see a changed record constructor set" was wrong for the compared API tier.
`CompatibilityPromiseTest` (api-boundary) now pins this by comparing small previous/new releases with japicmp: six
forbidden changes are reported as incompatible, and a new component next to the previous constructor and a new enum
constant (also in the middle) are accepted. A japicmp upgrade or option change that stops seeing these fails there.

The no-new-migration promise is checked by `FrozenMigrationTest` (annotation-processor): `Catalog` is a model that covers
column types, nullability, indexes, a value type, a nested value, an enum and child tables, and
`compatibility/migration/frozen/V1__generated.sql` is the migration it generates today. The processor must still
generate exactly that file, and must generate no new migration when it is on the classpath. Changing the frozen file
is the signal of a breaking change. Replaying migrations against the previous release's processor was not done: it
needs the old processor artifact on the build path for little extra signal over the frozen file.

`compatibility.md` "What the build checks" now lists the three checks and names what stays reviewed by hand (platform
baseline, meaning of a constant or component, generation rules the frozen model does not cover).

No public behaviour changed: no cheat sheet, recipe, benchmark or changelog change is needed.
<!-- SECTION:NOTES:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->
