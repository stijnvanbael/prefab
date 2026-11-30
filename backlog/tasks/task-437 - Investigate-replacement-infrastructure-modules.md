---
id: TASK-437
title: Investigate replacement infrastructure modules
status: In Progress
assignee: []
created_date: '2026-11-30 15:59'
updated_date: '2026-11-30 17:22'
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
Investigate how new infrastructure modules can replace the existing `prefab-terraform` module and provision
**local Docker, GCP, Azure and AWS** from either a clean-slate environment or an existing enterprise infrastructure
to a running Prefab application. The existing Terraform module will be deprecated; this spike defines the
replacement and migration approach, not the deprecation implementation.

Terraform is no longer required. Prefer the smallest practical dependency footprint and operational setup, while
retaining reliable provisioning and safe secret handling. Do not select a tool, provider SDK, module structure,
cloud service mapping or invocation mechanism before comparing the alternatives.

"Clean slate" means no pre-created application infrastructure. State the minimum host tools and initial account,
billing and authorization prerequisites separately, and identify which remaining steps can be automated. Include
the application deployment and runtime wiring, not just resource creation.

Enterprise environments already provide most prerequisites. Investigate explicit bindings to existing
accounts/projects/subscriptions, networks/subnets, registries, compute environments, databases, messaging,
identities, secret stores, DNS and certificates where applicable. Support a mix of reused resources and explicitly
requested application-owned additions. Referencing a resource must not implicitly import it into Prefab ownership
or require broad bootstrap/admin permissions. Respect enterprise policies and externally managed lifecycles.

### Scope and investigation inputs

- Inventory `terraform/`, its GCP writer, generated resources, tests and public documentation.
- Reuse existing application/domain metadata and inspect the completed TASK-382 local-run capability before
  proposing another local workflow. Distinguish ephemeral development/test support from managed application
  infrastructure and persistent local Docker deployments.
- Review TASK-119 (Azure), TASK-120 (AWS) and TASK-182 (standalone Terraform plugin). Their previous Terraform,
  processor integration and service choices are candidates to revisit, not constraints on the replacement.
- Include packaging, registry creation/image publication, compute, networking/ingress/TLS, identities,
  persistence, messaging, secret storage, application configuration and health checks where applicable.
- Investigate lifecycle and security together: bootstrap credentials, least privilege, secret creation and
  injection, rotation, provisioning state, repeat runs, recovery and teardown.
- Investigate enterprise integration alongside clean-slate bootstrap, including resource identifiers/endpoints,
  compatibility and permission validation, private connectivity, organization policies and existing secret
  references. Missing or inaccessible prerequisites must produce actionable errors, not duplicate resources or
  fallback public infrastructure.

### Non-scope

Do not implement all four providers, deprecate/remove the existing module, provision paid cloud resources or use
real credentials as part of this planning task. Any live-cloud experiment requires explicit authorization and a
cost/cleanup plan. Do not assume Kubernetes, Terraform or another orchestration platform is mandatory.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Record the current Terraform module's capabilities, dependencies, extension points and user-facing contracts, plus gaps against clean-slate provisioning. Assess reuse of TASK-382 and identify affected consumers, examples and documentation.
- [ ] #2 Produce a capability/bootstrap matrix for local Docker, GCP, Azure and AWS. For each, list initial prerequisites, automatable steps, proposed resources and Prefab capability mappings, unsupported combinations, unavoidable manual steps and the path to a deployed application with a passing health check. Explicitly assess managed-service compatibility rather than assuming MongoDB/Kafka API equivalence.
- [ ] #3 Compare viable approaches such as Docker-native tooling, provider CLIs/native templates, direct SDK/API calls and optional infrastructure-as-code tools. Explain any rejected approach. Quantify required executables, direct/transitive dependencies, distribution footprint and version/maintenance burden; recommend a minimal-dependency approach without requiring Terraform or adding provider tooling to unrelated application runtimes.
- [ ] #4 Propose module/provider boundaries, metadata reuse and an explicit user invocation/configuration contract, with example commands from clean slate through application readiness for every target. Normal compilation must not provision infrastructure. Identify extension/override points and separate shared lifecycle behavior from provider-specific capabilities without committing to unnecessary abstractions.
- [ ] #5 Document a threat model and secret lifecycle for local Docker and each cloud: initial authentication, short-lived/workload identities where supported, least-privilege provisioning versus runtime access, secure secret generation/storage/injection/rotation and cleanup. Address leakage through generated files, repository/build artifacts, process arguments, environment exposure, logs/errors, outputs, temporary files, state and backups; define protected storage wherever sensitive material must persist.
- [ ] #6 Define preview/confirmation semantics, idempotency, drift and resource ownership/import, concurrent execution, partial-failure recovery and safe teardown. Include cost visibility, default protection of persistent data and externally owned resources, and explicit consent for destructive changes.
- [ ] #7 Supply a bounded feasibility proof for the recommended approach using a representative Prefab application and at least one target, with reproducible commands, dependency measurements and readiness evidence. Use local or credential-free mocked/dry-run experiments unless live-cloud work is explicitly authorized; label unverified cloud assumptions. Propose provider contract/smoke tests and synthetic-secret leakage checks across success and failure paths. On this machine, never pull/start images outside `crazcoresupwep004.azurecr.io/`, including helper images; record blocked experiments.
- [ ] #8 Record the recommendation, alternatives, evidence, limitations and open decisions in an ADR. Define a staged deprecation/migration path for `prefab-terraform`, including existing generated configurations and resource/state ownership, with no silent resource recreation or destructive migration.
- [ ] #9 Create or refine thin follow-up tasks in milestone m-10 for the shared contract, local Docker, GCP, Azure, AWS and Terraform deprecation/migration as justified by the findings. Reconcile TASK-119, TASK-120 and TASK-182 rather than leaving contradictory active requirements or duplicating delivery work. Include dependencies, measurable acceptance criteria, examples, focused verification and all applicable living-document updates; do not mark provider delivery complete based on this spike.
- [ ] #10 Extend the four-target matrix and proposed configuration/commands to cover existing enterprise infrastructure as well as clean-slate bootstrap. Define per-resource reuse versus explicit creation, required identifiers/endpoints, compatibility and least-privilege permission checks, enterprise policy/private-network constraints and existing secret-store/identity integration without copying secret values. Referenced resources remain externally owned: no implicit import, modification, rotation or deletion, including on failure or teardown. Missing/incompatible/inaccessible bindings fail explicitly without creating replacements or weakening security. Include reproducible credential-free fixtures or dry-run evidence for a mostly pre-provisioned environment and a mixed reuse/create environment, demonstrating readiness wiring, scoped planned changes and preservation of externally owned resources.
<!-- AC:END -->

## Analysis

<!-- SECTION:ANALYSIS:BEGIN -->
### Phase 1: baseline inventory (2026-11-30)

- `terraform/pom.xml` contributes `prefab-terraform` to the root reactor. It has six direct declared dependencies:
  the annotation processor (compile), Spring Boot starter (provided), and four test dependencies. An offline
  Maven dependency-tree measurement (`mvn -o -pl terraform -am dependency:tree -DoutputType=json
  -DoutputFile=target/dependency-tree.json`) resolved 162 unique artifact nodes in the current module's tree,
  including 74 compile/provided nodes; these are graph entries, **not download sizes or a proposed new tool's
  footprint**. The replacement must not inherit the annotation processor or Spring starter merely to provision.
- The `META-INF/services/be.appify.prefab.processor.PrefabPlugin` entry loads `GcpTerraformPlugin` during Java
  compilation. Its `writeAdditionalFiles` hook passes `ClassManifest`s to `GcpTerraformWriter`, which also reads
  `PrefabContext` event metadata and probes the compiler classpath for JDBC/MongoDB/Pub/Sub types. The writer emits
  under compiler `CLASS_OUTPUT/terraform/gcp/`; no infrastructure is applied. The plugin API is provisional per
  decision-009. Output ownership and incremental compilation need investigation before extracting metadata.
- Unconditional output: `main.tf`, `variables.tf`, `outputs.tf`, `cloud_run.tf`, `artifact_registry.tf`, `iam.tf`.
  Conditional output: `cloud_sql.tf` and `vpc.tf` for JDBC, `firestore.tf` for MongoDB, `pubsub.tf` and files for
  generic topics/handlers when Pub/Sub is present, and `load_balancer.tf` for REST operations. Dynamic topic
  expressions are warned about rather than resolved. Generated output is constrained to GCP and a selected
  subset of Prefab modules; six fixture/generation tests pass, but completed TASK-118 explicitly left
  `terraform validate` and a credentialed plan/example unverified.
- **Not an application deployment workflow:** the generated Cloud Run template only sets
  `SPRING_PROFILES_ACTIVE` and a reference to an image not built or published by Prefab. It does not wire JDBC
  connection properties, Pub/Sub configuration, schema registry, probes or domain/DNS ownership. `iam.tf` uses
  project-wide bindings and `cloud_run.tf` unconditionally grants `allUsers` the invoker role: unsuitable defaults
  for enterprise/private targets. `cloud_sql.tf` puts a random database password into a Terraform-managed SQL
  user and Secret Manager version; such values must be treated as sensitive provisioning state, not assumed
  protected merely because a secret store is used. It also never injects the secret into the Cloud Run container.
  `firestore.tf` selects `FIRESTORE_NATIVE`, **not** Firestore's MongoDB-compatibility data access mode; the current
  mapping cannot be assumed to run `prefab-mongodb`. Ordinary Pub/Sub subscriptions use a `-subscription`
  suffix rather than the documented per-handler runtime name; verify actual runtime pairing in a later test.
  These are inventory findings, not changes to the supported legacy module. TASK-438 separately tracks the
  legacy secret/state, IAM and public-access risks while that module remains published.
- User-facing contract: `backlog/docs/modules.md` documents the optional compile-time Terraform module and
  explicitly warns it generates configuration rather than provisioning. The root POM includes the module;
  no example POM opts into it, and there is no GCP `terraform plan` example. The GCP tests and generated `.tf`
  files are migration inputs; `backlog/docs/modules.md`, module/package references, the extension-point guide,
  and any cookbook/agent material added for the new capability will need review at deprecation time. Do not
  misrepresent a planning-only spike as a current public feature change.
- TASK-382 uses `prefab-test`'s **test-scoped**, in-memory backend via `mvn test-compile spring-boot:test-run`.
  Its ephemeral data and dev-only authentication are excellent for a credential-free readiness baseline, but
  it does not provision persistent Docker/cloud resources and must not be used as a production fallback. The
  existing `LocalApplicationSmokeTest` checks a live HTTP response, documentation and event handling. Targeted
  offline tests (`GcpTerraformWriterTest`, six tests; `LocalApplicationSmokeTest`, one test) passed with zero
  failures and no containers; they do **not** prove any replacement provider yet.

### Options to investigate, not an accepted architecture

| Candidate | Potential benefit | Main unresolved cost or risk |
|---|---|---|
| Local Docker Compose | Existing Docker install can own app/sidecars and attach to external networks; secret files are supported | Current host has Docker 29.6.1 but `docker compose` is unavailable; Compose secrets are bind-mounted files, not encrypted storage. Image policy prevents starting ordinary Postgres/Kafka/helper images here. |
| Cloud CLIs and native resources | GCP `gcloud`, Azure `az`/Bicep, AWS `aws`/CloudFormation can deploy app resources without provider Java SDKs | Three separate CLI/version contracts; GCP Deployment Manager is discontinued; imperative GCP changes need a credible plan/ownership/rollback mechanism. Only Azure CLI is installed locally. |
| Direct Java SDK/API calls | One packaged Java provisioning application, potentially no external cloud CLI | Large provider dependency graphs, authentication/bootstrap and error handling, bespoke planner/drift/state security; must measure before claiming simpler. |
| Optional OpenTofu/Terraform or other IaC runner | Declarative plans and multi-provider state may simplify lifecycle | External binary/providers, sensitive state, import hazards and the migration burden; Terraform **cannot** become a mandatory prerequisite. |

### Provider and enterprise feasibility questions

| Target | Clean-slate starting point | Existing-resource integration to verify |
|---|---|---|
| Docker | Host Docker/Compose and approved images, app build, network/volumes and selected Postgres/MongoDB/Kafka/compatible brokers | External network, DB and broker endpoints, protected local secret file, image and listener bindings; never start duplicate services on a missing reference. |
| GCP | Account/billing, project, enabled APIs and deployment identity before Cloud Run/registry, selected persistence/messaging, network and secrets | Existing project, service identity, VPC, registry, SQL/Pub/Sub, secrets and ingress; Firestore with MongoDB compatibility requires Enterprise edition and a distinct data access mode, then feature-level verification. |
| Azure | Subscription/providers/authorization before resource group, Container Apps/registry, selected database/messaging and Key Vault | Existing resource group, managed environment, VNet, ACR, managed identity, secret references and certificate; Kafka endpoint on Event Hubs does not establish Kafka Streams compatibility. |
| AWS | Account/billing, IAM and region before ECS/Fargate/ECR, selected RDS/SNS/SQS/MSK, networking and Secrets Manager | Existing cluster, subnets, security groups, registry, IAM roles, database/broker and secret ARNs; DocumentDB's MongoDB compatibility needs feature-level proof. |

All rows above are research hypotheses, not a commitment to provision every service or a promise of production
equivalence. In every enterprise mode, external IDs must be validated without adoption; an application-owned
addition needs a separate explicit creation request and a scoped deployment identity. Service account/role policies,
private DNS and network reachability, runtime configuration, HTTP health and an actual artifact build/deploy must be
tested. Recording only successful resource creation is not "app running."

### Primary references checked

- [GCP Deployment Manager deprecation](https://docs.cloud.google.com/deployment-manager/docs/deprecations):
  support ended April 2026, so do not adopt it as a new declarative option.
- [Firestore editions and data access modes](https://docs.cloud.google.com/firestore/native/docs/editions-overview),
  [MongoDB mode differences](https://docs.cloud.google.com/firestore/mongodb-compatibility/docs/behavior-differences),
  [Amazon DocumentDB differences](https://docs.aws.amazon.com/documentdb/latest/developerguide/functional-differences.html),
  [Azure Cosmos DB MongoDB feature support](https://learn.microsoft.com/en-us/azure/cosmos-db/mongodb/feature-support-60):
  compatibility claims require the application's operations and tests.
- [Docker Compose secrets](https://docs.docker.com/compose/how-tos/use-secrets/) and
  [external networking](https://docs.docker.com/compose/how-tos/networking/#use-a-pre-existing-network);
  [Cloud Run secret references](https://cloud.google.com/run/docs/configuring/services/secrets),
  [Azure Container Apps secrets](https://learn.microsoft.com/en-us/azure/container-apps/manage-secrets),
  [ECS Secrets Manager injection](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/secrets-envvar-secrets-manager.html):
  references avoid putting values into generated source, but runtime environment exposure and rotation
  semantics vary. Azure `listSecrets` permissions can expose plaintext; restrict them separately.
- [Azure Bicep existing-resource declarations](https://learn.microsoft.com/en-us/azure/azure-resource-manager/bicep/existing-resource),
  [ARM what-if](https://learn.microsoft.com/en-us/azure/azure-resource-manager/bicep/deploy-what-if),
  [CloudFormation change sets](https://docs.aws.amazon.com/AWSCloudFormation/latest/UserGuide/using-cfn-updating-stacks-changesets.html)
  and [drift detection](https://docs.aws.amazon.com/AWSCloudFormation/latest/UserGuide/using-cfn-stack-drift.html).
  These are starting points, not proof of safe provider-neutral planning or non-destructive cloud deployment.

### Phase 2: bounded credential-free Docker configuration probe

`backlog/prototypes/task-437/` contains two **non-deployable** Docker YAML fixtures derived from the real
showcase variant's PostgreSQL and Kafka dependencies. The enterprise fixture declares one app service and
references an external network, database/broker endpoints and external secret; the mixed fixture adds only an
application-owned PostgreSQL service, private network and persistent volume. Both parsed successfully with
`docker stack config -c <fixture>` (exit 0), and neither output contained secret *values*. This verifies the
referenced-versus-owned shape of these files and illustrates Spring Boot `configtree:` secret-file binding; it
does not validate external references, actual Docker Compose behavior, image availability, networking, data
retention, failure redaction or health. No images were pulled or started. Docker Compose is absent here and
the application image is deliberately a nonexistent placeholder. The existing in-memory readiness test (one
passed) is a separate baseline, not a Docker deployment proof. Therefore AC #7 and #10 remain open.

Next investigation gate: validate an explicit metadata/configuration contract and lifecycle/secret behavior
against a *real* provider dry-run or approved Docker Compose environment before accepting an ADR or declaring
any provider implementation-ready. Test failure and missing-binding paths as well as successful plans. Do not
silently replace unavailable enterprise services.
<!-- SECTION:ANALYSIS:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
1. Inventory the current Terraform and local-run paths and record findings here.
2. Compare tooling and complete the four-target capability, dependency and bootstrap/reuse matrices.
3. Evaluate secrets and lifecycle failure modes before selecting an approach.
4. Run a bounded feasibility proof and enterprise reuse/mixed-mode fixtures, capture evidence and distinguish verified behavior from assumptions.
5. Write the ADR and re-slice the milestone, including reconciliation of the historical Terraform proposals.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Initial planning: `terraform/pom.xml` identifies the existing artifact as `prefab-terraform`; its implementation and
fixture tests currently target GCP. TASK-119 and TASK-120 specify additional compile-time Terraform writers, while
TASK-182 specifies moving generation to a dedicated Maven goal. These are conflicting historical directions to
resolve in this spike, not evidence that a replacement provisioning architecture has been selected.

Requirement refinement (2026-11-30): clean-slate provisioning alone is insufficient. Treat integration into
mostly pre-provisioned enterprise environments as an equal design input, with explicit resource bindings,
least-privilege access and a strict boundary between externally owned resources and Prefab-created additions.
Investigate this in the same spike rather than selecting a separate provisioning architecture in advance.

Spike started 2026-11-30: inventory, source-backed feasibility questions and a static Docker configuration probe
are recorded above. The task is In Progress; no replacement provider or deprecation behavior has been implemented.
Cloud and Docker provisioning remain untested. This machine has no `gcloud`, `aws`, Terraform or OpenTofu executable,
and its Docker installation does not include Compose. Do not install tools or pull disallowed container images
merely to create an artificial cloud-readiness claim. TASK-438 tracks immediate risks for users of the still
published legacy Terraform module.
<!-- SECTION:NOTES:END -->
