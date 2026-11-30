---
id: task-441
title: Provision GCP applications
status: To Do
assignee: []
created_date: '2026-11-30 18:00'
updated_date: '2026-11-30 19:30'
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
Deliver the GCP provider using TASK-439 and accepted ADR-019: **native gcloud/API operations are the default**.
Terraform/OpenTofu/Infra Manager are separately enabled opt-ins, never fallback or prerequisite. Follow the
[final spike design](../prototypes/task-437/findings.md): conservative action plans and per-resource validation,
not a claim of full declarative cross-service preview. Include bootstrap, image publication, app deployment and
runtime wiring, not only resource templates. No legacy migration is required.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Clean-slate and enterprise reuse/mixed-mode examples document project, billing, API enablement, identity, quota and least-privilege prerequisites and fail without silently replacing missing bindings.
- [ ] #2 Native plans compare observed owned fields, use per-service validateOnly where supported and disclose every unsupported/unverified check. Digest-bound approval, exact owned-ID journal, operation reconciliation and available version/ETag preconditions cover create/narrow compute updates. Unsafe backing-service mutations/replacements fail explicitly; no Infra Manager default.
- [ ] #3 App packaging, registry publication, private-by-default compute, resource-specific runtime identity/secret references and readiness are verified end to end.
- [ ] #4 PostgreSQL, MongoDB and Kafka/Eventing combinations are capability-gated against actual Prefab driver operations; unsupported combinations fail clearly.
- [ ] #5 Synthetic-secret checks cover plan, failure output, generated artifacts and any managed state; no plaintext credential appears in source or command output.
- [ ] #6 Credential-free tests prove existing resources remain externally owned and a mixed plan contains only requested new resources; live-cloud testing requires separate approval and cost plan.
- [ ] #7 GCP docs, example/recipe, cheat-sheet, benchmark and generated agent context are updated.
- [ ] #8 First vertical slice wires Cloud SQL PostgreSQL, least-privilege app DB role/grants, Secret Manager references, Cloud Run identity/private network/probes and Artifact Registry image digest. Secret initializer safely transports values through protected API/stdin channels and reconciles partial DB/secret writes; never passwords in CLI arguments, journals or error bodies. IAM DB auth requires verified driver/connector token renewal.
- [ ] #9 Capability mapping includes GCP Managed Service for Apache Kafka with private networking and supported IAM/mTLS auth; actual Prefab Streams/admin/schema behavior is verified before claiming support. Native Firestore is not a MongoDB substitute; unverified managed combinations require explicit compatible external bindings.
- [ ] #10 Secret rotation has version/rollout/rebind semantics; mounted values do not imply Spring/config/client pools reload. CI federation requires preapproved trust and runtime secret access is resource-scoped. Missing permissions cannot grant broad roles or expose public ingress.
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 Focused provider tests and a health-checked representative application example pass.
- [ ] #2 Native preview limitations, enterprise ownership and authorized cloud validation evidence are documented; no legacy Terraform migration prerequisite.
<!-- DOD:END -->
