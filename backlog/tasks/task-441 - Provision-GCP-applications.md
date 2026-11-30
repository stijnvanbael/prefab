---
id: task-441
title: Provision GCP applications
status: To Do
assignee: []
created_date: '2026-11-30 18:00'
updated_date: '2026-11-30 18:00'
labels:
  - infrastructure
  - gcp
milestone: m-10
dependencies:
  - TASK-439
priority: medium
type: feature
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Deliver the GCP provider using the shared contract from TASK-439. Resolve the decision-019 open question first:
Infra Manager is optional and avoids a local Terraform executable but still uses Terraform configuration; a
Terraform-syntax-free path must not be advertised until native `gcloud` preview, ownership and recovery semantics
are demonstrated. Include application build/deploy and runtime wiring, not only resource templates.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Clean-slate and enterprise reuse/mixed-mode examples document project, billing, API enablement, identity, quota and least-privilege prerequisites and fail without silently replacing missing bindings.
- [ ] #2 Chosen GCP path has repeatable preview and approval semantics; no local Terraform executable is required if Infra Manager is used, and HCL use is explicit.
- [ ] #3 App packaging, registry publication, private-by-default compute, resource-specific runtime identity/secret references and readiness are verified end to end.
- [ ] #4 PostgreSQL, MongoDB and Kafka/Eventing combinations are capability-gated against actual Prefab driver operations; unsupported combinations fail clearly.
- [ ] #5 Synthetic-secret checks cover plan, failure output, generated artifacts and any managed state; no plaintext credential appears in source or command output.
- [ ] #6 Credential-free tests prove existing resources remain externally owned and a mixed plan contains only requested new resources; live-cloud testing requires separate approval and cost plan.
- [ ] #7 GCP docs, example/recipe, cheat-sheet, benchmark and generated agent context are updated.
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 Focused provider tests and a health-checked representative application example pass.
- [ ] #2 Terraform and application migration boundaries are documented without resource recreation.
<!-- DOD:END -->
