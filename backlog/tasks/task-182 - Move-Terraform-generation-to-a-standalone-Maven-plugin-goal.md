---
id: TASK-182
title: Move Terraform generation to a standalone Maven plugin goal
status: To Do
assignee: []
created_date: '2026-05-08 16:38'
updated_date: '2026-11-30 18:00'
labels: []
dependencies:
  - TASK-437
priority: low
ordinal: 163000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
**Historical proposal, blocked by TASK-437.** Its explicit-invocation principle is retained for consideration, but
do not implement a Terraform-specific Maven goal until the replacement module/CLI boundary and migration approach
are decided. Reconcile this task with TASK-439 and TASK-444 after decision-019 is reviewed.

Move Terraform generation out of the annotation processor (which runs at `mvn compile`) into a dedicated `prefab-terraform-maven-plugin` with an explicit `mvn prefab:terraform` goal. Infrastructure teams can invoke it on demand; application developers are no longer affected by it during normal builds.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Terraform generation is removed from the annotation processor compile phase
- [ ] #2 A prefab-terraform-maven-plugin is created with an explicit 'terraform' goal
- [ ] #3 The goal is not bound to any default lifecycle phase
- [ ] #4 Developer Guide updated to remove Terraform from the compile-time artefacts section and add it to an Infrastructure section
- [ ] #5 Existing Terraform generation behaviour is preserved for users who invoke the plugin goal
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
