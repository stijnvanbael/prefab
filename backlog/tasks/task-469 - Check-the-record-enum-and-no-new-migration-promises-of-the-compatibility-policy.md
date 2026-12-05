---
id: TASK-469
title: Check the record, enum and no-new-migration promises of the compatibility policy
status: In Progress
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
- [ ] #1 Each record, enum and migration promise of the compatibility policy is either checked by the build or the policy says it is reviewed by hand
- [ ] #2 A change that adds a record component without keeping the previous constructor fails the build
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
