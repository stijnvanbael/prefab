---
id: task-443
title: Provision AWS applications
status: To Do
assignee: []
created_date: '2026-11-30 18:00'
updated_date: '2026-11-30 19:30'
labels:
  - infrastructure
  - aws
milestone: m-10
dependencies:
  - TASK-439
priority: medium
type: feature
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Deliver the AWS provider using the shared contract from TASK-439 and CloudFormation/CLI tooling. Support clean-slate
bootstrap where IAM authorization permits and enterprise resource ARNs, role reuse, VPC boundaries, policies and
Secrets Manager references without importing external resources into a Prefab-owned stack.
Follow [TASK-437's final design](../prototypes/task-437/findings.md) and accepted ADR-019. CloudFormation is the
native default; Terraform is never implicit. Start with a PostgreSQL/ECS vertical slice plus existing bindings.
No legacy migration is required.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Clean-slate and enterprise reuse/mixed-mode examples document account, region, billing, role assumption, quota and least-privilege prerequisites.
- [ ] #2 CloudFormation change sets show scoped planned changes before approval; external IDs/ARNs are references only and automatic resource import is prohibited.
- [ ] #3 ECS/Fargate deployment builds/publishes an immutable image, explicitly separates task execution role (image/secret injection and KMS) from application task role (runtime API calls), uses secret ARN references, applies private-by-default ingress and reaches readiness. Owned task/service changes stay under their stack owner.
- [ ] #4 RDS PostgreSQL, DocumentDB/MongoDB and MSK/Kafka combinations are validated against the actual Prefab drivers and feature set; SNS/SQS is not represented as Kafka equivalence.
- [ ] #5 Synthetic-secret checks cover templates, change-set output, failed runs, logs and state/backups; no plaintext credential is emitted.
- [ ] #6 Teardown retains persistent data by default and never modifies/deletes externally owned resources; drift and partial-failure recovery are tested.
- [ ] #7 AWS docs, example/recipe, cheat-sheet, benchmark and generated agent context are updated.
- [ ] #8 Data resources use DeletionPolicy: Retain and UpdateReplacePolicy: Retain where applicable plus service deletion protection. Change-set replacements require separate approval; default rollback cannot delete retained data/secrets. Record retained IDs and ongoing cost, without automatic import/adoption.
- [ ] #9 RDS-managed master secret is bootstrap/admin only, never the runtime DB credential. Explicit private initializer creates least-privilege app DB role/grants and its owned secret, or verifies supported IAM DB token refresh. Partial initialization is recoverable without logging credentials; account for managed-master-secret deletion with RDS.
- [ ] #10 Env-injected secret rotation requires coordinated DB/secret changes and fresh tasks/readiness before retiring old values; document residual container/admin exposure. Missing role passing, SCP, private endpoint/egress/DNS or KMS rights fail without broad grants/public fallback.
- [ ] #11 Offline template/command/failure and redaction tests are credential-free; separately authorized cloud environment/cost/cleanup plan provides actual private connectivity, compatibility and health evidence. Change-set validation alone never certifies success.
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 Focused provider tests and a health-checked representative application example pass.
- [ ] #2 Enterprise/mixed behavior, retention, role separation and rotation are documented without a legacy migration prerequisite.
<!-- DOD:END -->
