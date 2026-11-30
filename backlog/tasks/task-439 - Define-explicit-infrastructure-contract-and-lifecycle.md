---
id: task-439
title: Define explicit infrastructure contract and lifecycle
status: To Do
assignee: []
created_date: '2026-11-30 18:00'
updated_date: '2026-11-30 18:00'
labels:
  - infrastructure
  - contract
milestone: m-10
dependencies:
  - TASK-437
priority: high
type: feature
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Implement the shared, opt-in contract recommended by TASK-437 and decision-019. Infrastructure operations must not
run during normal compilation, and the contract must support a clean slate, mostly pre-provisioned enterprise
environments and mixed reuse/create configurations without implicitly taking ownership of external resources.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A versioned, user-owned configuration explicitly selects target and per-resource `existing`, `create` or unused state; absent resources are never created implicitly.
- [ ] #2 Existing bindings require identifiers and needed endpoints/region, validate read-only access and fail clearly for missing, inaccessible, incompatible, policy-blocked or unreachable resources; they are never imported, modified, rotated or deleted.
- [ ] #3 Normal Maven compilation has no provisioning side effects. Explicit preflight and provider-native preview/apply paths report owned changes and require approval before apply; where native preview is unavailable (Compose), clearly show that limitation and require explicit approval for scoped apply. Repeat apply, concurrency and partial failure behavior are defined and tested.
- [ ] #4 Teardown produces a separate reviewed plan, excludes externally owned resources and protects persistent data by default; cost and exposure are shown where provider tooling supports them.
- [ ] #5 Secret inputs are references only; synthetic-secret tests show no value leakage through generated files, arguments, logs, error output, build artifacts, state or backups. Local secret-file permissions and cloud runtime identity are documented.
- [ ] #6 A credential-free fixture proves enterprise reuse-only and mixed reuse/create plans, including readiness wiring and no duplicate or destructive fallback behavior.
- [ ] #7 Reference docs, affected recipes and cheat-sheet entries, benchmark task and generated agent context are updated for any public behavior introduced.
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 Focused contract, failure-path and secret-leakage tests pass.
- [ ] #2 Shared contract and migration examples are documented and build-verified.
<!-- DOD:END -->
