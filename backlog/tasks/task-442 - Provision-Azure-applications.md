---
id: task-442
title: Provision Azure applications
status: To Do
assignee: []
created_date: '2026-11-30 18:00'
updated_date: '2026-11-30 19:30'
labels:
  - infrastructure
  - azure
milestone: m-10
dependencies:
  - TASK-439
priority: medium
type: feature
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Deliver the Azure provider using the shared contract from TASK-439 and native Bicep/ARM tooling. Support clean-slate
bootstrap where authorization permits and enterprise resource IDs, policies, private networking, managed identities
and Key Vault references without adopting external resources.
Follow [TASK-437's final design](../prototypes/task-437/findings.md) and accepted ADR-019. Terraform is never the
default; no legacy migration is required. Start with a PostgreSQL/Container Apps vertical slice and existing
bindings before automating every managed-service combination.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Clean-slate and enterprise reuse/mixed-mode examples document subscription, provider registration, identity, quota, role and policy prerequisites.
- [ ] #2 Bicep existing-resource bindings and `what-if` preview show only explicitly managed changes; apply requires approval and inaccessible bindings fail without creating substitutes.
- [ ] #3 Container Apps deployment builds/publishes the artifact, uses managed identity and secret references, sets deliberate ingress, and reaches readiness.
- [ ] #4 PostgreSQL, Cosmos MongoDB and Event Hubs/Kafka combinations are tested against actual Prefab operations and API/tier limits; retain or meet TASK-023's Kafka compatibility contract before advertising reuse.
- [ ] #5 Synthetic-secret checks cover generated parameters, command failures, logs and outputs; secret values do not enter templates or artifacts.
- [ ] #6 Teardown protects persistent data and never modifies/deletes external resources.
- [ ] #7 Azure docs, example/recipe, cheat-sheet, benchmark and generated agent context are updated.
- [ ] #8 Pin/test CLI/Bicep versions supporting required what-if diagnostics/validation levels (CLI 2.76+ for documented levels). Explain full versus ProviderNoRbac/Template validation and required permissions. Unknown/ignored critical changes block approval; what-if is neither a complete diff nor a read-only permission oracle.
- [ ] #9 Use Incremental mode only, and never redeclare a shared VNet/parent/identity merely to add app-owned resources: omitted properties of a declared resource may reset. Preflight existing IDs rather than assuming reference construction proves existence. Exact-ID teardown never deletes a reused resource group.
- [ ] #10 Key Vault template-deployment permissions/settings on existing vaults require prior approval, not automatic enablement. Distinguish provisioning secure parameters from runtime managed-identity refs, coordinate app DB initialization/rotation and explicit revision rollout, restrict listSecrets and document code-deploy authority as secret-use authority.
- [ ] #11 Offline template/command/failure tests and synthetic-secret scans run without cloud credentials; a separate authorized environment/cost plan covers private data-plane/readiness and real provider compatibility before advertising verified support.
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 Focused provider tests and a health-checked representative application example pass.
- [ ] #2 Enterprise/mixed behavior, preview limits, ownership and rotation are documented without a legacy migration prerequisite.
<!-- DOD:END -->
