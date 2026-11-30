---
id: task-444
title: Deprecate and migrate prefab-terraform
status: To Do
assignee: []
created_date: '2026-11-30 18:00'
updated_date: '2026-11-30 18:00'
labels:
  - infrastructure
  - migration
milestone: m-10
dependencies:
  - TASK-439
  - TASK-440
  - TASK-441
  - TASK-442
  - TASK-443
  - TASK-438
priority: medium
type: feature
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Deprecate the legacy `prefab-terraform` module only after replacement providers and the legacy security follow-up
(TASK-438) have a verified migration path. Existing generated `.tf` files, Terraform state and deployed resources
remain owned by their current users unless they explicitly transfer ownership; deprecation must not trigger apply,
import, replacement or teardown.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Publish a staged deprecation/removal schedule and version-compatible warning before removing any artifact or compile-time extension.
- [ ] #2 Document how users preserve and back up existing generated configuration, remote/local state, secrets and deployed resources while switching invocation.
- [ ] #3 Replacement modules can reference existing Terraform-managed resources read-only without importing or mutating them; ownership transfer, if supported, is a separate explicit reviewed migration.
- [ ] #4 Migration dry-run proves no duplicate creation or destructive change for representative existing GCP resources and has a rollback/recovery guide.
- [ ] #5 Update module docs, examples, release/deprecation notes and relevant recipes/cheat-sheet/benchmark/agent context; remove obsolete TASK-119, TASK-120 and TASK-182 requirements without losing relevant history.
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 Focused migration checks pass for generated configuration and resource/state ownership.
- [ ] #2 Deprecation is communicated before removal and the recovery path is verified.
<!-- DOD:END -->
