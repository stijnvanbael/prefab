---
id: TASK-437
title: Investigate replacement infrastructure modules
status: In Progress
assignee: []
created_date: '2026-11-30 15:59'
updated_date: '2026-11-30 18:00'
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
- [x] #9 Create or refine thin follow-up tasks in milestone m-10 for the shared contract, local Docker, GCP, Azure, AWS and Terraform deprecation/migration as justified by the findings. Reconcile TASK-119, TASK-120 and TASK-182 rather than leaving contradictory active requirements or duplicating delivery work. Include dependencies, measurable acceptance criteria, examples, focused verification and all applicable living-document updates; do not mark provider delivery complete based on this spike.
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

### Phase 3: provider-native tooling and contract (2026-11-30)

The best-fit direction is **opt-in, provider-specific infrastructure modules invoked explicitly outside normal
compilation**, using provider-native tools and keeping cloud SDKs out of application runtime dependencies. It avoids
a mandatory Terraform binary and avoids a cross-cloud resource abstraction that would conceal real service gaps.
Keep the common contract limited to explicit ownership, preflight, preview/approval, readiness and teardown rules;
resource definitions and service-specific options remain provider-owned. Do not copy the current annotation-processor
hook into a provisioning lifecycle. A later optional application-capability manifest may reuse stable Prefab metadata,
but must not infer resource creation from the full compile/test classpath.

Candidate module boundaries are a small provider-neutral configuration/validation/lifecycle module plus opt-in,
separately packaged Docker, GCP, Azure and AWS provider adapters/assets. Provider selection must not pull the other
providers' tooling or dependencies into the selected module or application runtime. Invocation packaging (an
explicit Maven goal versus a separate Prefab CLI) remains open; either must be manually invoked and must not be
bound to compile/package. The existing processor SPI is provisional and is not the provisioning extension point.
The versioned user-owned configuration is the source of ownership and secret references; any generated capability
manifest is advisory and must be based on stable Prefab metadata, not dependency presence. Illustrative invocation:
`prefab infra preflight --config infra.yaml --target gcp`, then provider-native preview, followed by a separately
approved apply. These command names are not a public interface.

| Target | Candidate native path | Reuse and create boundary | Current caveat / evidence gap |
|---|---|---|---|
| Docker | Docker Compose; external executable/plugin, not a Maven or application dependency | Compose `external` resources and endpoint/secret-file bindings are read-only references; explicitly declared services/volumes are app-owned | Docker is installed but Compose is not. Stack parsing proved YAML shape only, not Compose behavior or runtime. Compose secret files are mounts, not encrypted-at-rest storage. |
| GCP | Optional Cloud Infrastructure Manager (Infra Manager) for declarative preview/apply/state, plus a separate Cloud Run build/deploy step | Use provider identifiers/data lookups for external resources and declare only requested resources as managed. GCP project, billing and initial authorization remain prerequisites | Infra Manager is managed, but requires Terraform configuration and familiarity with Terraform; no local Terraform executable is required. Its managed state/revision records still need sensitive-state review. It does not deploy the application. Pure `gcloud` commands avoid HCL but are imperative and have not demonstrated an equivalent safe preview/drift workflow. This is the material Terraform-free GCP gap. |
| Azure | Azure CLI with Bicep and ARM `what-if`/deployment | Bicep `existing` declarations and parameters can reference enterprise resource IDs without adding them to the deployment; new resources are declared in the deployment | Requires `az` and the Bicep CLI component; CLI/template versions and organization policy are external prerequisites. No authorized what-if has been run here. |
| AWS | AWS CLI and CloudFormation templates/change sets | Pass external ARNs/IDs as inputs and reference them; a change set applies only the stack's declared resources. CloudFormation resource import is a separate explicit ownership transfer and must never be automatic | Requires AWS CLI v2 and account/role bootstrap. Change sets and drift detection are stack-scoped; no credentialed plan or import-boundary experiment has been run here. |

#### Capability mapping: proposed first slices, not service-equivalence promises

| Prefab capability | Local Docker | GCP | Azure | AWS |
|---|---|---|---|---|
| Application compute and HTTP | Compose service; host port is explicit | Cloud Run; request private ingress unless public ingress is explicitly approved | Container Apps; request internal ingress unless public ingress is explicitly approved | ECS/Fargate service; create a public load balancer only when explicitly approved |
| PostgreSQL | Explicit app-owned container with persistent volume, or external endpoint | Cloud SQL PostgreSQL | Azure Database for PostgreSQL Flexible Server | Amazon RDS for PostgreSQL |
| MongoDB API | Approved compatible image or external endpoint | Firestore Enterprise edition with MongoDB-compatible data access mode, not the existing writer's `FIRESTORE_NATIVE` output | Cosmos DB MongoDB API/version selected explicitly | Amazon DocumentDB |
| Kafka | Existing broker endpoint or explicitly approved broker image; do not presume another broker is API-equivalent | Existing/partner Kafka endpoint unless a separately operated broker is explicitly requested; no supported managed Kafka mapping is established by this spike | Event Hubs Kafka endpoint is a candidate, but Kafka Streams is documented as preview on Premium/Dedicated tiers; validate the app's exact client/API/features | Amazon MSK |
| Provider event services | No implied translation from Kafka to another broker | Pub/Sub | Event Hubs | SNS/SQS; separate Prefab SNS/SQS integration, not a transparent Kafka substitute |
| Secret/runtime identity | External local file mount with OS protections; no secret value in Compose YAML | Secret Manager reference and workload identity | Key Vault reference and managed identity | Secrets Manager reference and task role |

Before creating or reusing a persistence or broker resource, validate the selected Prefab module's exact driver,
protocol operations, versions, TLS/authentication and feature set. MongoDB compatibility is not MongoDB identity:
Firestore's MongoDB mode has edition/data-access requirements, DocumentDB documents functional differences, and
Cosmos DB exposes version-specific feature support. Likewise, Azure's Kafka endpoint has tier/feature constraints
and Pub/Sub or SNS/SQS are different application contracts from Kafka. Unsupported or unverified combinations must
fail preflight or require an explicitly configured external service; never create a substitute silently.

#### Proposed ownership, configuration and lifecycle contract

Configuration is an explicit, versioned, user-owned input (illustrative shape only; not a public schema):

```yaml
apiVersion: prefab.dev/infrastructure/v1
target: gcp
application:
  image: registry.example/team/orders:2026.12
  readinessUrl: https://orders.internal.example/actuator/health/readiness
resources:
  network:
    mode: existing
    id: projects/example/global/networks/private-apps
  registry:
    mode: existing
    id: projects/example/locations/us-central1/repositories/apps
  postgres:
    mode: existing
    endpoint: 10.20.0.5:5432
    secretRef: projects/example/secrets/orders-db-password/versions/7
  compute:
    mode: create
    cpu: 1
    memory: 512Mi
    ingress: private
```

`mode: existing` requires a provider-native identifier and, where required, an endpoint/region. It is inspected with
read-only permissions, not imported, changed, rotated or deleted; missing, inaccessible, incompatible, policy-blocked
or unreachable bindings are errors. `mode: create` is an explicit request to create and own that resource and must
state its material sizing, network exposure and persistence/retention choices. Omitted optional resources are not
created. Compute is an app-owned deployment only when explicitly selected; an externally deployed application mode
must return artifact/configuration outputs without applying compute changes. A mixed configuration is valid and must
show only the requested additions in preview. Secret fields accept provider-native references (or protected local
file paths), never secret values. No fallback from an unavailable binding to a public or newly provisioned resource.

The proposed command lifecycle is: (1) package/build the application artifact; (2) `preflight` validates required
provider tools, identity, resource IDs, policy, permissions, private connectivity and module/service compatibility;
(3) use the provider's native preview/change set to report creates, updates, deletes, ownership, exposure and cost
where available; (4) `apply` requires a separate explicit approval and acts only on resources owned by this
deployment; (5) deploy or publish the application using runtime secret references and workload identity; (6) poll
the configured readiness endpoint and report failure without tearing down data; (7) `destroy` requires a new
plan/approval, excludes external resources, and retains persistent data by default. Compose has no equivalent
provider-native plan: `docker compose config` is static normalization, not a prediction of runtime changes. A
Docker adapter must show the exact owned project/services/volumes and require explicit apply approval, while clearly
labeling change prediction as limited. These semantics are proposed, not implemented or verified.
Repeated apply must be idempotent and serialized per deployment state. Partial failure leaves the successful owned
resources inspectable for re-plan/retry; no automatic broad rollback or cleanup. Secret values must not enter plans,
shell arguments, generated source, logs, build outputs or command results. Provider-managed secret generation must
not emit values; any state holding sensitive values must be protected and its backups/retention/access reviewed.

Candidate command choreography (illustrative, not runnable until resource templates and a compatible Prefab
application image exist):

| Target | Validate/preview/apply | Build, deploy and readiness |
|---|---|---|
| Docker | `docker compose -f compose.yaml config` is static validation only; after reviewing the exact app-owned project/resources and approving, `docker compose -f compose.yaml up --build --wait` | Build only from approved/local sources; use Compose health checks and verify `http://localhost:<published-port>/actuator/health/readiness`. Do not run this in the current environment because Compose is missing and its images are disallowed by local policy. |
| GCP | `gcloud infra-manager previews create projects/<project>/locations/<location>/previews/<id> --service-account projects/<identity-project>/serviceAccounts/<service-account> --gcs-source gs://<bucket>/<configuration>`; inspect the preview, then `gcloud infra-manager deployments apply projects/<project>/locations/<location>/deployments/<deployment> --service-account projects/<identity-project>/serviceAccounts/<service-account> --gcs-source gs://<bucket>/<configuration>` | After the registry exists, `gcloud builds submit --tag <region>-docker.pkg.dev/<project>/<repository>/<app>:<tag> .`, then `gcloud run deploy <app> --image <image> --region <region> --ingress internal --no-allow-unauthenticated`; verify the readiness URL from a network location that can reach the private service. Infra Manager and Cloud Run ownership must be split explicitly to avoid dual management. |
| Azure | `az deployment group what-if --resource-group <group> --template-file infra/main.bicep --parameters @infra/parameters.json`; after reviewing changes, `az deployment group create --resource-group <group> --template-file infra/main.bicep --parameters @infra/parameters.json` | Once ACR exists, `az acr build --registry <registry> --image <app>:<tag> .`, then `az containerapp update --name <app> --resource-group <group> --image <registry>.azurecr.io/<app>:<tag>` for an explicitly app-owned app; poll its configured readiness URL. |
| AWS | `aws cloudformation create-change-set --stack-name <stack> --change-set-name <change-set> --template-body file://infra/template.yaml --change-set-type CREATE`, inspect with `aws cloudformation describe-change-set --stack-name <stack> --change-set-name <change-set>`, then execute with `aws cloudformation execute-change-set --stack-name <stack> --change-set-name <change-set>` only after approval | Once ECR exists, authenticate with `aws ecr get-login-password --region <region> | docker login --username AWS --password-stdin <account>.dkr.ecr.<region>.amazonaws.com`, build/push the image, register the task definition from a file containing secret references only, update only the explicitly app-owned ECS service, then poll its configured readiness URL. |

These are command-shape examples, not proof of end-to-end provisioning. GCP's commands and options are grounded in the
Infra Manager preview/deployment docs; Azure/AWS commands show their native preview/change-set lifecycle. Docker's
static config command is not a plan. Resource
schemas, executable CLI versions, quoting on Windows, role definitions, image pipeline details, readiness polling
and failure recovery still need a runnable example per provider. The GCP `gcloud run deploy` example intentionally
separates application deployment from Infra Manager resource state; the chosen owner and drift rules need an ADR.

#### Tool and dependency cost comparison

The existing Terraform artifact still measures **162 unique Maven artifact nodes in its module dependency tree,
including 74 compile/provided nodes**; this is the only measured Java dependency baseline. With provider-native CLI
execution, the target design adds **zero provider SDK artifacts to the application's runtime classpath**; Java
dependency counts for any future standalone orchestration module are not measured yet and must be measured from its
actual POM before implementation. External tool contracts are one Docker Compose installation (local), one `gcloud`
installation (GCP), one `az` installation with Bicep (Azure), and one AWS CLI v2 installation (AWS); only the
provider selected for a deployment should be required. These tools are independently versioned and maintained by
their vendors. Exact package download/disk sizes are platform/release-specific and are not available from this
machine for Docker Compose, gcloud or AWS CLI; no size estimate is claimed. This machine has Azure CLI and Docker
CLI, but neither Compose nor gcloud/AWS CLI; Terraform/OpenTofu are absent.

Direct Java SDK/API provisioning would remove the external CLI requirement but adds at least three separately
versioned cloud SDK surfaces plus custom authentication, idempotency, planning, locking, drift and state handling.
The SDK dependency graph and distribution sizes have not been measured, so this spike does not claim that approach
is smaller. Infra Manager is the only GCP path found here with documented declarative preview and managed state;
it uses Terraform configuration and therefore is an optional GCP-specific compromise, not a Terraform-free path.
Plain gcloud commands remain a candidate only if a bounded experiment proves safe preview, ownership and recovery.
Provider-native templates are the preferred investigation path for Azure/AWS because they expose native preview
semantics; do not claim these are uniformly cross-cloud or fully verified.

### Primary references checked

- [GCP Deployment Manager deprecation](https://docs.cloud.google.com/deployment-manager/docs/deprecations):
  support ended April 2026, so do not adopt it as a new declarative option.
- [Google Cloud Infrastructure Manager overview](https://docs.cloud.google.com/infrastructure-manager/docs/overview):
  managed Terraform-based deployments support preview/revisions/state but do not deploy applications.
- [Firestore editions and data access modes](https://docs.cloud.google.com/firestore/native/docs/editions-overview),
  [MongoDB mode differences](https://docs.cloud.google.com/firestore/mongodb-compatibility/docs/behavior-differences),
  [Amazon DocumentDB differences](https://docs.aws.amazon.com/documentdb/latest/developerguide/functional-differences.html),
  [Azure Cosmos DB MongoDB feature support](https://learn.microsoft.com/en-us/azure/cosmos-db/mongodb/feature-support-60):
  compatibility claims require the application's operations and tests.
- [Azure Event Hubs Kafka support](https://learn.microsoft.com/en-us/azure/event-hubs/azure-event-hubs-apache-kafka-overview):
  Kafka Streams support is currently public preview and limited to Premium/Dedicated tiers.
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

The provider-native comparison, illustrative resource contract, lifecycle proposal and command choreography are
recorded in Phase 3. Decision-019 captures the proposed architecture and keeps the GCP Terraform-syntax trade-off
open. Follow-up slices TASK-439 through TASK-444 now depend on this spike; TASK-444 also depends on TASK-438 so
legacy security issues are handled before module removal. TASK-119, TASK-120 and TASK-182 remain historical inputs
until the spike's recommendation is reviewed; no original Terraform-only acceptance criteria should be implemented
in parallel with the replacement.
<!-- SECTION:ANALYSIS:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
1. Inventory the current Terraform and local-run paths and record findings here.
2. Compare tooling and complete the four-target capability, dependency and bootstrap/reuse matrices. (In progress:
   provider paths and contract shape recorded; exact package size/SDK graphs remain unmeasured.)
3. Evaluate secrets and lifecycle failure modes before selecting an approach. (Proposed semantics recorded; no
   failure-path secret-leakage experiment yet.)
4. Run a bounded feasibility proof and enterprise reuse/mixed-mode fixtures, capture evidence and distinguish
   verified behavior from assumptions. (Static Docker Stack parse only; Compose/runtime readiness remains blocked.)
5. Write the ADR and re-slice the milestone, including reconciliation of the historical Terraform proposals.
   (Proposed ADR and TASK-439 through TASK-444 created; legacy task dependencies/reconciliation still need final
   review.)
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

Continuation (2026-11-30): compared provider-native paths and recorded the explicit reuse/create contract, security
and lifecycle proposals, representative commands, compatibility constraints and measured dependency limits above.
Decision-019 is proposed, not accepted; GCP Infra Manager retains Terraform configuration as an optional trade-off.
Added contract, provider and migration follow-up tasks TASK-439 through TASK-444. TASK-119, TASK-120 and TASK-182
now depend on this spike and explicitly prohibit parallel implementation of their historical Terraform-only criteria.
Acceptance criteria #2-#8 and #10 remain open: no Compose or cloud apply/preview was run, no readiness check was
performed on the Docker target, exact external package sizes and new SDK graphs are unmeasured, and secret
failure-path scans are not implemented.
<!-- SECTION:NOTES:END -->
