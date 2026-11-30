---
id: TASK-437
title: Investigate replacement infrastructure modules
status: Done
assignee: []
created_date: '2026-11-30 15:59'
updated_date: '2026-11-30 19:30'
labels:
  - infrastructure
  - spike
milestone: m-10
dependencies: []
priority: medium
type: spike
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Investigate opt-in infrastructure modules for **local Docker, GCP, Azure and AWS**, from a clean slate or
mostly pre-provisioned enterprise environment to a running Prefab application. Minimize tools/dependencies,
keep secrets safe, and separate provisioning from ordinary compilation/application runtime.

Final owner clarification (2026-11-30): legacy `prefab-terraform` was never used and may be removed without
migration or staged deprecation. Terraform must be explicitly opt-in, not the default (including managed
Terraform). This spike is document/theoretical research only: no target environment exists. Deployment,
credentialed preview, readiness evidence and new installed-footprint measurements are not completion gates.
Docker can be validated in CI during implementation. Earlier execution/migration requirements are superseded
by this explicit scope change, not represented as delivered work.

Include initial account/billing/trust prerequisites, bootstrap automation, app packaging/deployment and wiring,
capability compatibility, private enterprise bindings, ownership, secrets, lifecycle and follow-up verification.
Do not implement the four providers, remove the old module, install tools, provision environments or use real
cloud credentials in this spike.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Inventory the legacy generator's resources, dependencies, SPI and documentation; distinguish TASK-382's test-scoped in-memory run from persistent infrastructure.
- [x] #2 Document prerequisites, automatable steps, manual boundaries and theoretical app-to-readiness paths for Docker/GCP/Azure/AWS, including clean-slate, enterprise and mixed reuse/create.
- [x] #3 Compare native tooling, SDKs and optional IaC; recommend Terraform-free defaults and isolated provider tooling. Quantify tool counts and available baseline dependencies; explicitly disclose unmeasured replacement graph/byte sizes and hand their measurement to implementation.
- [x] #4 Define proposed module boundaries, versioned configuration, metadata reuse, offline rendering and explicit commands for every target, without compile/package side effects or a new mandatory cross-cloud control plane.
- [x] #5 Document threat model, bootstrap/deploy/runtime authority and per-target secret generation/storage/injection/rotation/cleanup, including logs, arguments, state, files, artifacts and backups.
- [x] #6 Define preview limitations, approval freshness, ownership, concurrency, idempotency, drift, recovery, cost visibility and safe retained-data teardown; reject external adoption or public fallback.
- [x] #7 Provide official-source-backed feasibility analysis and paper scenarios, clearly separate historical static evidence from future execution, and specify Docker CI/provider contract, readiness and secret-failure tests without requiring an environment in this spike.
- [x] #8 Finalize ADR-019 with decisions, alternatives, constraints and evidence limits; record unused legacy removal with no migration or replacement-provider dependency.
- [x] #9 Create/refine TASK-439 through TASK-444 in m-10 with dependencies, measurable verification and living-document requirements. Close TASK-119/120/182 and TASK-438 explicitly as superseded, not implemented.
- [x] #10 Cover explicit IDs/endpoints, private connectivity, identity/secret references, enterprise policies and least privilege; paper-walkthrough reuse/mixed scenarios preserve externally owned resources on success, failure and teardown.
<!-- AC:END -->

## Analysis

<!-- SECTION:ANALYSIS:BEGIN -->
The final, source-backed result is [Infrastructure investigation: final design](../prototypes/task-437/findings.md).
It supersedes the earlier candidate GCP Infra Manager default, Compose preview claim, managed Kafka gap,
migration/hardening dependencies and live-proof gate. Official documentation was collected before final authoring
to allow unattended completion.

### Baseline actually inspected

- `terraform/pom.xml`: six direct dependencies. Offline dependency-tree output recorded 162 unique artifact nodes,
  74 compile/provided. Counts are not installed/download bytes or removable net reactor dependencies.
- `META-INF/services/be.appify.prefab.processor.PrefabPlugin` loads `GcpTerraformPlugin`;
  `writeAdditionalFiles` calls `GcpTerraformWriter`, reading `ClassManifest`, `PrefabContext` and classpath types.
  The processor SPI is provisional (decision-009); it is not the replacement provisioning extension point.
- Output under `CLASS_OUTPUT/terraform/gcp/`: main/variables/outputs, Cloud Run, Artifact Registry, IAM;
  conditional Cloud SQL/VPC, Firestore, Pub/Sub/topic handlers and load balancer. This only generates GCP
  configuration, not app image build/publication, apply, runtime JDBC/secret wiring or verified health.
- Risks: unconditional `allUsers` invoker, broad project IAM, password in Terraform state, absent runtime secret
  binding, `FIRESTORE_NATIVE` not MongoDB mode, and subscription/runtime pairing requiring verification.
  TASK-438 captured these risks; owner-confirmed non-use makes removal the resolution, not a hardening prerequisite.
- Root reactor and module/extension-point docs reference the generator; no example POM opts in. TASK-444 must
  remove the SPI/artifact/reactor/docs/release/CI references without presenting proposed replacements as shipped.
- TASK-382's `mvn test-compile spring-boot:test-run` uses test-scoped in-memory infrastructure and dev-only auth,
  not persistent Docker/cloud services. Its existing smoke test is an independent baseline.

### Historical execution evidence, not provider proof

Six `GcpTerraformWriterTest` tests and one `LocalApplicationSmokeTest` passed earlier without containers.
`enterprise.yml` and `mixed.yml` under the prototype parsed with Docker Stack's static parser. They contain
placeholder app images and external Swarm-style secrets and are not deployable Compose examples. Nothing proves
runtime connectivity, secret recovery, cloud compatibility or readiness for the replacement.

No containers/cloud resources were started; Compose/gcloud/AWS CLI/Terraform/OpenTofu are absent here. Do not
install them to manufacture proof outside the final scope. The workstation image policy permits only full names
beginning `crazcoresupwep004.azurecr.io/`, including helpers. Runtime tests belong to TASK-440/441/442/443.

### Final findings

Choose Compose, native GCP CLI/API, Azure Bicep/ARM and AWS CloudFormation; Terraform/Infra Manager are optional
extensions only, never automatic fallback. GCP does have Managed Service for Apache Kafka; IAM/mTLS/private
networking and actual client/Streams/schema compatibility still need implementation tests. Compose supports
`--dry-run`; it and GCP per-resource `validateOnly` are not full cross-resource plans or runtime proofs.

Specify a Maven plugin with explicit goals and selected provider plugin dependencies, zero provider SDKs in the
app, no lifecycle auto-binding, and a small shared manifest/plan/approval/journal contract. Keep cloud resources
provider-specific. Bound native GCP writes rather than inventing a universal IaC engine; reject unsafe mutations.
Enterprise bindings never become managed resources; data-plane checks require an authorized network caller.

The report includes provider/bootstrap/capability/dependency matrices, proposed configuration and commands,
stage ordering, failure/ownership/retention rules, per-provider secret flows, paper scenarios, future verification
and official sources. This establishes document-level feasibility, not measured deployment correctness.
<!-- SECTION:ANALYSIS:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
1. Inventory the generator/local-run paths and record actual evidence.
2. Research official provider docs up front; compare native defaults, optional IaC and dependency budgets.
3. Finalize theoretical contract, security/lifecycle, enterprise/clean-slate paths and honest evidence limits.
4. Accept ADR-019 and align m-10/TASK-439-444; close superseded legacy proposals.
5. Complete this document-only spike; hand Docker CI and cloud execution to provider implementation.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Completed under the owner's final document-only scope. No replacement provider or module removal is implemented.
TASK-439 owns shared tooling/contract, TASK-440 Docker + CI, TASK-441/442/443 native cloud slices, TASK-444 independent
unused legacy removal. Superseded tasks retain their unchecked original implementation criteria and closure notes;
none is claimed to have delivered a provider or security fix.

No public behavior changes, so no recipe, cheat-sheet, generated app context or executable benchmark is introduced
for an unavailable API. Implementation tasks require these alongside their released behavior. The final report
states that new dependency sizes, native environment validation and operational secret guarantees remain unverified.
<!-- SECTION:NOTES:END -->
