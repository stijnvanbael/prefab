---
id: task-439
title: Define explicit infrastructure contract and lifecycle
status: To Do
assignee: []
created_date: '2026-11-30 18:00'
updated_date: '2026-11-30 19:30'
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
Use the [final spike contract](../prototypes/task-437/findings.md). Deliver the explicit Maven plugin and selected
provider dependency model, not another runtime or annotation-processor provisioning hook. Terraform, including
managed Terraform, is opt-in only; do not make an optional adapter a prerequisite of native providers.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A versioned, user-owned configuration explicitly selects target and per-resource `existing`, `create` or unused state; absent resources are never created implicitly.
- [ ] #2 Existing bindings require identifiers and needed endpoints/region, validate read-only access and fail clearly for missing, inaccessible, incompatible, policy-blocked or unreachable resources; they are never imported, modified, rotated or deleted.
- [ ] #3 Explicit Maven render/preflight/plan/apply/status/destroy goals have no compile/package binding. Provider adapters load only in the plugin realm, without Spring/processor/all-provider dependencies or auto-install/auth side effects. Default engine is native; absent Terraform tooling never blocks native use.
- [ ] #4 Teardown produces a separate reviewed plan, excludes externally owned resources and protects persistent data by default; cost and exposure are shown where provider tooling supports them.
- [ ] #5 Secret inputs are references only; synthetic-secret tests show no value leakage through generated files, arguments, logs, error output, build artifacts, state or backups. Local secret-file permissions and cloud runtime identity are documented.
- [ ] #6 A credential-free fixture proves enterprise reuse-only and mixed reuse/create plans, including readiness wiring and no duplicate or destructive fallback behavior.
- [ ] #7 Reference docs, affected recipes and cheat-sheet entries, benchmark task and generated agent context are updated for any public behavior introduced.
- [ ] #8 Plans label offline/simulated/provider-validated/observed evidence. Compose dry-run and per-service GCP validation are not full IaC plans. Apply rejects offline/stale plans and requires a digest covering manifest/tool/template/image versions, provider/account/region and observed versions; unknown destructive actions block.
- [ ] #9 Exact owned-ID journal, provider operation IDs and preconditions support repeat apply, collision/drift detection and safe resume after timeout or partial success. OS locks or atomic shared leases serialize writers; distributed apply without configured safe coordination is rejected. External bindings remain external even on errors.
- [ ] #10 Dependency/tool manifest measures direct/transitive Java nodes, selected executable/runtime versions, download and installed bytes per supported platform, with zero provider SDKs in the app and zero provider tools for ordinary compile/test. No unpinned implicit install.
- [ ] #11 Tests cover fresh bootstrap/registry-before-image ordering, missing rights/policy/quota, private data-plane checks labeled not-verified without a caller, stale approval, lease conflict, failed initialization between DB/secret writes and negative secret redaction on stdout/stderr/arguments/artifacts. Public ingress, replacement, data destruction and shared IAM mutation never become automatic fallbacks.
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 Focused contract, failure-path and secret-leakage tests pass.
- [ ] #2 Shared contract and clean-slate/enterprise/mixed examples are documented and build-verified; no legacy migration work is introduced.
<!-- DOD:END -->
