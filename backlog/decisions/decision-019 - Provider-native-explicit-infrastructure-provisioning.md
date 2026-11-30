---
id: decision-019
title: Provider-native explicit infrastructure provisioning
date: '2026-11-30'
status: accepted
related_tasks:
  - TASK-437
  - TASK-439
  - TASK-440
  - TASK-441
  - TASK-442
  - TASK-443
  - TASK-444
---

## Context

The compile-time GCP `prefab-terraform` generator does not provision infrastructure or deploy an application.
The owner confirms it was never used and may be removed without migration. The replacement must support Docker,
GCP, Azure and AWS, clean-slate bootstrap and existing enterprise infrastructure, minimal dependencies and safe
secrets. Terraform must be opt-in, never the default. TASK-437 is explicitly a document/theoretical spike, not a
deployment experiment: no target environment exists.

The [final investigation](../prototypes/task-437/findings.md) records provider documentation, the inspected baseline,
capability/bootstrap/tool matrices, proposed configuration/commands and validation handoff. Acceptance of this
design does not certify operational compatibility, a public API, installed sizes or a production-ready provider.

## Decision

- Use **Docker Compose, native GCP CLI/API operations, Azure CLI/Bicep/ARM and AWS CLI/CloudFormation** as defaults.
  Terraform/OpenTofu and GCP Infra Manager (which uses Terraform) require a separately enabled adapter/tool/state
  configuration and explicit selection. Never fall back to them after a native failure.
- Provisioning uses explicit Maven plugin goals, no automatic compile/package binding. Separate shared contract
  and selected provider adapters in the plugin realm; add zero provider SDKs to application runtime. Exact proposed
  artifact/schema/goal names in the report are implementation inputs, not shipped APIs.
- Share only manifest/preflight/plan/approval/journal/readiness/teardown semantics; keep resource schemas and
  service compatibility provider-specific. Do not implement a universal cross-cloud resource graph or new mandatory
  cluster/control plane. Stable metadata may advise requirements; classpath presence never authorizes creation.
- Existing resources remain externally owned, validated read-only and excluded from mutation/rotation/deletion.
  Creation is explicit; collisions do not imply adoption. Shared-policy/identity/network changes require separately
  authorized resources and may not be smuggled into app deployment.
- Be honest about preview: Compose has `--dry-run`; GCP service-specific `validateOnly` is limited; ARM what-if may
  have unknown/skipped changes; CloudFormation change sets do not guarantee success. Label evidence, bind approval
  to fresh observations/digests, block unknown destructive actions and restrict GCP writes to safely supported
  operations. An offline plan is not executable approval.
- Journal exact owned IDs and operation progress with serialized/leased writes, drift checks and non-destructive
  recovery. Retain persistent data by default; separate destroy approval and replacement policies are mandatory.
  No broad automatic rollback, shared project/group deletion, or public-network fallback.
- Use secret references, federation and scoped bootstrap/deploy/runtime identities. Initialization must connect real
  DB users/grants to their secret versions; a generated secret alone is insufficient. Prevent values in files,
  arguments, logs/errors, state/artifacts and backups except deliberately protected secret storage. Native helper
  transports must be safe or fail explicitly. Document residual runtime/admin exposure and coordinated rotation.
- Remove the unused legacy artifact/SPI/reactor/docs references in independent TASK-444. No staged deprecation,
  state/resource migration, legacy compatibility or prior security-hardening/provider-delivery prerequisite.

## Alternatives

- **Mandatory Terraform/OpenTofu or Infra Manager default:** rejected by owner requirement. Managed Terraform does
  not become Terraform-free by hiding the local executable. It remains a possible explicit future extension.
- **Java SDKs for all providers:** not selected; extra SDK/auth/version graphs and planning/state work without a
  demonstrated benefit. Narrow JDK HTTP use for secret-safe transport is allowed; do not hand-build whole SDKs.
- **Standalone CLI distribution:** not selected initially; Maven already exists and can isolate tools/dependencies
  without adding another runtime/installer. Invocation remains explicit.
- **Compile-time provisioning, implicit import or classpath-driven resource creation:** rejected; compilation is
  neither authorization nor consent to own resources.
- **One normalized managed-service map:** rejected; Firestore/Cosmos/DocumentDB and Kafka endpoints are not universal
  substitutes. GCP managed Kafka exists, but protocol/auth/Streams/schema compatibility still requires tests.
- **Kubernetes/Pulumi/CDK/Crossplane mandatory platform:** unnecessary operational/framework burden for the first
  slices. Bind to enterprise-provided endpoints rather than impose a new control plane.

## Consequences and verification

Each selected provider has a pinned tool contract; ordinary app compilation needs none. Azure also needs Bicep,
Docker also Compose. CLIs have distribution costs; TASK-439 must measure actual adapter/tool graphs and bytes, not
claim zero footprint merely because Maven runtime dependencies are zero.

The native GCP default trades full declarative planning for a bounded, conservative action plan/journal with
explicit unsupported mutations. That limit is accepted, not an unresolved reason to switch the default to Terraform.
Provider implementation must prove idempotency, permissions, safe failure/secret behavior and health-checked
vertical slices. Docker can run in CI with approved images; cloud execution waits for an explicitly authorized
environment/cost plan. This spike requires none.

TASK-439 owns shared tooling, TASK-440 Docker, TASK-441/442/443 clouds and TASK-444 legacy removal. TASK-119/120/182
and TASK-438 are superseded proposals, not delivered implementations. Public documentation/recipes/cheat-sheet/
benchmark/generated-context changes accompany the implementation that exposes each feature.
