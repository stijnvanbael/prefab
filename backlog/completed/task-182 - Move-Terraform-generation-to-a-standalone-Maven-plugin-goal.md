---
id: TASK-182
title: Move Terraform generation to a standalone Maven plugin goal
status: Done
assignee: []
created_date: '2026-05-08 16:38'
updated_date: '2026-11-30 19:30'
labels: []
dependencies:
  - TASK-437
milestone: m-10
priority: low
ordinal: 163000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
**Closed as superseded, not implemented (2026-11-30).** TASK-437 and accepted ADR-019 retain explicit Maven goals
in TASK-439, but do not extract/preserve the unused Terraform writer. TASK-444 removes it directly without migration
or compatibility. The original criteria below remain unchecked and historical; no plugin was delivered by closure.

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

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Superseded by TASK-439 (native-default explicit provisioning goals) and independent TASK-444 (unused generator
removal). Future Terraform support must be a separate explicit opt-in, never the default or the old compiler hook.
Preserving old generation behavior and creating prefab-terraform-maven-plugin are not active requirements.
<!-- SECTION:NOTES:END -->
