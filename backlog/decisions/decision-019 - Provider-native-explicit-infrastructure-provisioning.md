---
id: decision-019
title: Provider-native explicit infrastructure provisioning
date: '2026-11-30'
status: proposed
related_tasks:
  - TASK-437
  - TASK-438
  - TASK-119
  - TASK-120
  - TASK-182
---

## Context

The published `prefab-terraform` module is a GCP annotation-processor plugin that emits Terraform configuration
during compilation; it neither provisions the resources nor deploys a running application. Its current output has
important security and compatibility gaps, tracked separately in TASK-438. The infrastructure milestone now
requires local Docker, GCP, Azure and AWS, including both clean-slate bootstrap and enterprise reuse, without
requiring Terraform or adding provider dependencies to application runtimes.

The spike found provider-native lifecycle differences: Compose can describe local services and external resources;
Azure Bicep/ARM and AWS CloudFormation offer provider-scoped preview mechanisms; GCP Infra Manager offers managed
preview/state but requires Terraform configuration and does not deploy applications. MongoDB- and Kafka-compatible
services also have provider-specific feature and tier limitations.

## Proposed decision

- Infrastructure operations must be explicit, outside normal compilation, and opt-in per target.
- Keep provider integrations separate and use provider-native tooling/templates where their preview and ownership
  semantics are adequate. Do not introduce cloud SDKs into application runtime dependencies.
- Define a small shared user contract for preflight, explicit `existing` versus `create` ownership, preview/approval,
  readiness and safe teardown. Keep resource schemas and service compatibility provider-specific.
- Existing resources are validated read-only and remain externally owned. Only explicitly declared additions are
  managed. Never silently import, replace, expose publicly, rotate or delete an external resource.
- Accept secret references, not secret values, in the configuration. Use workload identities where available and
  prevent secret values from appearing in generated files, command arguments, logs, output, or unprotected state.
- Do not infer infrastructure creation from compile-classpath presence. Stable application metadata may inform
  requirements, but the application owner must explicitly choose which resources to create or bind.
- Treat Google Cloud Infra Manager as an optional GCP candidate only: it avoids a local Terraform executable but
  still requires Terraform syntax and managed-state security review. Do not claim a Terraform-free GCP preview
  path until a `gcloud`-native alternative proves equivalent ownership, preview and recovery behavior.

This ADR remains **proposed** until the GCP trade-off and the minimum accepted provider-tool installation burden are
reviewed. No provider implementation or migration should begin before that review and the shared contract task.

## Alternatives considered

- **One mandatory Terraform/OpenTofu workflow:** rejected because it makes one tool and its state backend a
  prerequisite for every target and carries the current state/import migration hazards.
- **Direct Java SDKs for all providers:** not selected because the dependency graphs were not measured and Prefab
  would own a cross-cloud planner, idempotency, concurrency, drift, recovery and state-security implementation.
- **Compile-time provisioning or implicit resource generation:** rejected because compilation is not an approval
  boundary and cannot safely distinguish external prerequisites from resources Prefab is authorized to own.
- **One normalized managed-service map:** rejected because the GCP/Azure/AWS services are not transparent
  substitutes for every MongoDB, Kafka or provider-event feature.

## Consequences

Provider CLI/template versions become explicit prerequisites of each selected target, but unrelated providers and
the application runtime do not inherit them. The common lifecycle contract can be tested independently; each
provider still needs its own credential-free reuse/create fixtures, native preview evidence, compatibility checks
and health-checked vertical slice. GCP remains a product decision, and local Docker runtime validation remains
blocked in the current environment by the missing Compose executable and image policy.

Existing Terraform users keep ownership of their generated files, backend/state and deployed resources. Migration
must bind to those resources explicitly; it must not import or recreate them by default. Deprecation proceeds only
after replacement paths and user-facing migration guidance are available.
