---
id: task-443
title: Provision AWS applications
status: To Do
assignee: []
created_date: '2026-11-30 18:00'
updated_date: '2026-11-30 18:00'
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
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Clean-slate and enterprise reuse/mixed-mode examples document account, region, billing, role assumption, quota and least-privilege prerequisites.
- [ ] #2 CloudFormation change sets show scoped planned changes before approval; external IDs/ARNs are references only and automatic resource import is prohibited.
- [ ] #3 ECS/Fargate deployment builds/publishes the artifact, uses task roles and secret references, applies deliberate ingress and reaches readiness.
- [ ] #4 RDS PostgreSQL, DocumentDB/MongoDB and MSK/Kafka combinations are validated against the actual Prefab drivers and feature set; SNS/SQS is not represented as Kafka equivalence.
- [ ] #5 Synthetic-secret checks cover templates, change-set output, failed runs, logs and state/backups; no plaintext credential is emitted.
- [ ] #6 Teardown retains persistent data by default and never modifies/deletes externally owned resources; drift and partial-failure recovery are tested.
- [ ] #7 AWS docs, example/recipe, cheat-sheet, benchmark and generated agent context are updated.
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 Focused provider tests and a health-checked representative application example pass.
- [ ] #2 Enterprise and mixed-mode behavior and migration boundaries are documented.
<!-- DOD:END -->
