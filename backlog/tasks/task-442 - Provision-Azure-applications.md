---
id: task-442
title: Provision Azure applications
status: To Do
assignee: []
created_date: '2026-11-30 18:00'
updated_date: '2026-11-30 18:00'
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
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 Focused provider tests and a health-checked representative application example pass.
- [ ] #2 Enterprise and mixed-mode behavior and migration boundaries are documented.
<!-- DOD:END -->
