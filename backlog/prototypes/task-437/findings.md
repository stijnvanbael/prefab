# Infrastructure investigation: final design

Status: document-based spike concluded on 2026-11-30. Decision: [ADR-019](../../decisions/decision-019%20-%20Provider-native-explicit-infrastructure-provisioning.md).

**This is a design, not an available Prefab feature or a deployment verification.** Commands and configuration below
specify the implementation contract. No cloud environment exists for this spike; credentialed previews, deployment,
cost measurements, compatibility tests and readiness checks are not its acceptance gates. Docker validations can run
in CI during implementation. Earlier static Docker Stack parsing is historical evidence only.

## 1. Decision and scope

- Default to Docker Compose locally, native GCP CLI/API operations, Azure CLI/Bicep, and AWS CLI/CloudFormation.
  Terraform and managed Terraform (including GCP Infra Manager) are **explicit opt-ins**, never selected automatically.
- Provisioning is an explicitly invoked development/deployment tool, not an annotation-processor side effect,
  application runtime component or mandatory dependency of normal compilation.
- The owner confirmed the old `prefab-terraform` module was never used. It was removed in TASK-444 without migration,
  compatibility preservation, staged deprecation, or waiting for replacement providers. Removal is not evidence that
  the proposed replacement providers are available.
- Support clean-slate bootstrap and existing enterprise infrastructure with the same explicit per-resource ownership
  contract. Do not promise uniform managed-service compatibility or production certification.
- First vertical slices: app image + PostgreSQL + runtime secret/identity wiring + private networking + readiness;
  then provider messaging and additional persistence combinations. Existing-service binding is supported before
  automating every managed-service combination.

## 2. Bootstrap and enterprise matrix

Account creation, billing/contract acceptance, initial trust/authorization and ownership of DNS domains cannot be
conjured from an unauthenticated host. They remain explicit prerequisites. A bootstrap administrator and an ordinary
application deployer are different principals; an enterprise deployment must not require bootstrap privileges.

| Target | Initial tools / authority | Explicitly automatable clean-slate work | Enterprise inputs and checks | Application path and remaining manual boundary |
|---|---|---|---|---|
| Docker | Docker Engine/Desktop and Compose plugin; access to the selected daemon; approved build base/service images; JDK/Maven for app packaging | App image build; project-scoped networks, persistent volumes, selected service containers; protected generated local secrets; app container and loopback-bound ingress | Daemon/context and external network name, approved image digest, DB/broker endpoints, protected host secret-file path; existence, file ACL, DNS, TLS/auth and container-network reachability checks | Package app, build image, validate config, dry-run, approve, start with health checks, request readiness from the published loopback port. Host installation, daemon authority and image licensing remain operator responsibilities. Linux containers are the initial secret-file target. |
| GCP | `gcloud`; account/billing and initial project/organization authority or an existing project/deployer identity | Project creation/billing association when delegated; API enablement; service identity; Artifact Registry; VPC/subnet/private service connectivity; Cloud Run; Cloud SQL/PostgreSQL; selected Pub/Sub/Kafka; Secret Manager | Project/region, repository, runtime identity, VPC/subnet/connector or direct VPC configuration, instance ID and DB endpoint/name, broker/topic IDs, secret version references, ingress/DNS/cert policy. Validate identity use, region, organization policies, quota and egress/private DNS; do not rewrite shared IAM/VPC policies | Bootstrap only authorized prerequisites; build/push image; provision selected backing services; bind app config and secret references; deploy Cloud Run with explicit private ingress/auth; check readiness from an authorized private caller. Billing/folder rights, quota increases, DNS delegation and unavailable permissions remain external gates. |
| Azure | `az` and pinned Bicep component; tenant/subscription and federated/login authority | Provider registration if allowed; resource group; ACR; managed identity; Container Apps environment/app; network/private endpoints; PostgreSQL Flexible Server; Key Vault; selected Event Hubs | Subscription/resource group/location; ACR ID, managed environment/VNet/subnet IDs, managed identity ID, server/DB endpoint, vault secret URI/version, DNS/cert IDs. Check delegated subnet capacity, private DNS/egress, Azure Policy and resource/role assignment permissions | Bootstrap selected resources, build/push image, `what-if`, approve/apply app template, set startup/readiness probes and secret refs, check readiness from permitted network. Subscription creation, tenant admin, policy exemptions and DNS authority are external gates. |
| AWS | AWS CLI v2; account/billing, region and federated/assumed deployment role; Docker if building locally | ECR; ECS cluster/Fargate service/task definition; task/execution roles; explicit VPC/subnets/security groups/endpoints; RDS PostgreSQL; Secrets Manager; selected MSK or SNS/SQS; explicit ALB/TLS | Account/region, ECR/cluster ARNs, subnet and security-group IDs, execution/task role ARNs, DB endpoint/name, broker/topic/queue ARNs, secret and KMS ARNs, optional ACM/DNS IDs. Check role passing, SCPs, endpoint/egress routes and private DNS; never silently add a NAT or public IP | Build/push image after ECR exists, generate/inspect/execute change set, wait for task/service stability, verify app readiness over approved route. Account setup, organization policy changes, certificate validation and quota increases remain external gates. |

Networking checks have two stages: control-plane metadata/permission checks and a data-plane probe from the intended
runtime network. A laptop cannot prove private connectivity by reading cloud metadata. If the second stage cannot
run, report `not-verified`, never `passed`; readiness is incomplete until an authorized runtime/CI agent performs it.
There is no automatic public-network fallback.

### Capability choices

| Application capability | Local | GCP | Azure | AWS |
|---|---|---|---|---|
| PostgreSQL / JDBC / Flyway | Approved PostgreSQL image and persistent volume, or external server | Cloud SQL PostgreSQL | PostgreSQL Flexible Server | RDS PostgreSQL |
| MongoDB / streams state | Real approved MongoDB deployment, replica set where required, or external endpoint | Firestore Enterprise MongoDB mode is a candidate, not native Firestore equivalence | Explicit Cosmos MongoDB product/API version is a candidate | DocumentDB is a candidate |
| Kafka and Kafka Streams | Approved Kafka image or existing cluster; schema registry separately bound if needed | Google Cloud Managed Service for Apache Kafka or existing cluster; private networking, SASL/IAM or mTLS and client support require validation | Existing Kafka by default; Event Hubs Kafka endpoint only after TASK-023 validates the selected features/tier. Documented Streams/transactions support is preview on Premium/Dedicated | MSK or external Kafka; IAM/SASL/TLS client integration must be validated |
| Provider event APIs | No automatic Kafka-to-cloud-service translation | Pub/Sub for the Prefab Pub/Sub modules | Event Hubs only for the verified Kafka/native integration, not an invented Prefab platform | SNS/SQS for the Prefab SNS/SQS modules |
| Schema registry, object store, identity provider, custom domains | Explicit external bindings first | Explicit external bindings first | Explicit external bindings first | Explicit external bindings first |

Protocol compatibility is insufficient. Implementation tests must exercise generated repositories/migrations,
indexes, transactions, aggregation/change streams where used, Mongo replica-set requirements, event subscriptions,
consumer groups, stream internal topics/transactions, schema formats and TLS/auth token renewal. No claim is made
that Firestore/Cosmos/DocumentDB passes these tests. Unsupported combinations fail capability validation or use a
user-selected real compatible external service; they never trigger an automatic substitute.

## 3. Tool and dependency decision

| Option | Tool/distribution surface | Java/runtime impact | Decision and maintenance cost |
|---|---|---|---|
| Compose default | Docker + one Compose plugin; Buildx only when the chosen build requires it | Zero provider SDKs in the app; no Spring/processor dependency in provisioning | Chosen for local. Pin/test Engine/Compose versions and image digests. Native dry-run is available, but not a runtime proof or a transaction. |
| Native cloud defaults | One selected CLI: `gcloud`, `az` + Bicep, or AWS CLI v2; local Docker optional when using an existing/remote-built image | Zero cloud SDK artifacts added to the app; provider adapters load only in Maven's plugin realm | Chosen. Maintain three provider command/API contracts, not one universal resource model. GCP needs a limited operation journal, unlike a declarative stack engine. |
| Direct Java SDKs | At least three provider SDK families plus their auth/HTTP/transitive graphs; no cloud CLI necessarily required | Could be isolated in a tool, but SDKs are unnecessary for the default design | Not selected. Would not remove planning/state/recovery work. Exact Maven graph depends on unimplemented service selection and is deliberately not fabricated. Narrow secret-only REST calls using JDK HTTP are allowed where CLI transport cannot avoid plaintext arguments/output. |
| Terraform/OpenTofu | One chosen runner plus provider plugins and a protected backend; GCP Infra Manager instead adds enabled managed service/build/state resources and still Terraform syntax | No app dependency if isolated | Opt-in only. No fallback to this engine after a native failure. State, plans, provider versions and license/distribution constraints remain the user's explicit choice. |
| Pulumi / CDK / Kubernetes / Crossplane | Additional language/framework/tool/controller or cluster surface | More tooling and operational ownership than the first slices need | Not default. Existing enterprise platforms may supply already-deployed resources through bindings; no mandatory new control plane. |

Measured historical baseline: the legacy POM has **6 direct declarations**; its offline dependency tree contained
**162 unique artifact nodes**, including **74 compile/provided nodes**. These are not sizes or the removable net
reactor footprint. The new design's firm budgets are **0 provider SDKs in application runtime**, **0 provider tools
for ordinary compile/test**, **1 selected provider adapter**, and **1 selected cloud CLI** (Azure additionally
requires Bicep; Docker additionally requires Compose). JDK/Maven are already project tools, not bundled new runtimes.

No replacement POM or installer exists, so direct/transitive adapter counts and compressed/installed byte sizes
cannot honestly be measured in this document-only spike. CLIs include their own runtime/dependencies and are not
"free" because Maven does not see them. TASK-439 must publish a reproducible manifest per supported OS/architecture:
tool/version, direct/transitive Maven artifacts, compressed download bytes, installed bytes, bundled runtime and
license. Compare only the selected deployment path, excluding caches and shared prerequisites. Pin supported
versions in CI; unknown versions fail a compatibility check rather than silently downloading an unpinned tool.
For Azure use a version supporting what-if diagnostics and validation levels (documented in CLI 2.76+); other exact
minimums are chosen from CI verification, not guessed here.

## 4. Owning modules, metadata and invocation

Proposed module names, to be implemented by TASK-439:

- `infrastructure-core`: versioned manifest, validation, safe typed operation plan, approval, journal and errors.
  No dependency on Spring, annotation processor or any provider SDK.
- `infrastructure-maven-plugin`: explicit `render`, `preflight`, `plan`, `apply`, `status`, `destroy` goals, with
  **no default lifecycle binding**. Reuse Maven rather than distributing a second CLI/runtime.
- `infrastructure-docker`, `infrastructure-gcp`, `infrastructure-azure`, `infrastructure-aws`: adapters/assets added
  as explicit plugin dependencies, never normal application dependencies. Loading a provider must not install
  tools, authenticate, contact a cloud or provision anything.

Keep the provider interface internal until the first two implementations prove it; do not promise a new public SPI
on top of the provisional annotation-processor SPI. The tool consumes explicit app capabilities, resolved literal
topic/subscription names, HTTP port/health path and image digest. It does not reflectively load application classes
or infer production requirements from test dependencies. An optional later processor export can supply stable,
versioned metadata; no processor changes are required for the initial explicit manifest.

The app owner owns the input manifest. Rendered provider assets go to a dedicated ignored output directory, never
the app jar, `src`, or distributable compiler output. They contain references only. Provider-native fields (sizing,
network IDs, ingress, auth mode, topic options, retention) remain explicit rather than normalized away. User-supplied
template overrides are inputs to the same validation/approval policy, not an escape from ownership or secret checks.
Do not regenerate over a user's hand-edited source template.

### Manifest contract (illustrative, not a released schema)

```yaml
schemaVersion: 1
deployment: orders-dev
target: gcp
engine: native
location: us-central1
application:
  image: registry.example/orders@sha256:<digest>
  capabilities: [postgres, pubsub]
  port: 8080
  readiness:
    path: /actuator/health/readiness
    expectedStatus: 200
resources:
  project:
    mode: existing
    id: example-project
  network:
    mode: existing
    id: projects/example-project/global/networks/apps
  runtimeIdentity:
    mode: existing
    id: orders@example-project.iam.gserviceaccount.com
  postgres:
    mode: existing
    id: projects/example-project/instances/orders-db
    database: orders
    endpoint: postgres.internal:5432
    username: orders_app
    passwordRef: projects/example-project/secrets/orders-db/versions/7
  compute:
    mode: create
    name: orders
    cpu: 1
    memory: 512Mi
    ingress: internal
```

`engine` defaults to `native` and never to `terraform`; an explicit `engine: terraform` is accepted only with the
separately enabled adapter/tool/state configuration. It is not implemented by retaining the old compiler plugin.
The sample is incomplete until the user supplies the selected Pub/Sub/topic bindings, allowed image registry,
network attachment details and readiness caller. Validation must reject missing requirements, not invent defaults.

Each resource is `existing` (provider ID plus endpoints where needed), `create` (explicit owned specification),
or absent/unused. Classpath presence never implies `create`. A collision with an existing unowned ID is an error,
not an upsert/adoption. A newly declared identity/role assignment/private endpoint is a separately approved resource;
referencing a shared principal, network or secret never authorizes editing its parent policy. Reusing an existing
compute *environment* does not mean mutating an existing app service: select `compute.mode: create` for a new owned
app in that environment, or use render-only outputs for an externally managed app.

### Command contract

Configure the Maven plugin/provider dependency explicitly. The following goals are **proposed**, not invocable now.
`VERSION` denotes a pinned future artifact version. All configuration/plan paths below are Windows-style:

```powershell
mvn be.appify.prefab:prefab-infrastructure-maven-plugin:VERSION:plan "-Dprefab.infrastructure.config=infra\docker.yaml"
mvn be.appify.prefab:prefab-infrastructure-maven-plugin:VERSION:plan "-Dprefab.infrastructure.config=infra\gcp.yaml"
mvn be.appify.prefab:prefab-infrastructure-maven-plugin:VERSION:plan "-Dprefab.infrastructure.config=infra\azure.yaml"
mvn be.appify.prefab:prefab-infrastructure-maven-plugin:VERSION:plan "-Dprefab.infrastructure.config=infra\aws.yaml"
```

For each target: package the app normally; run `render` offline; run `preflight` with the selected identity when an
environment exists; `plan` creates a reference-only operation plan with digest; `apply` takes that exact plan and
approval digest; `status` waits for provider stability and configured readiness. A new plan/approval is required for
`destroy`. An offline plan must say `offline`/`not-verified`; it cannot be passed to `apply`.

Bootstrap is a separately planned stage (account/project/group APIs/identity/network/registry), followed by
image build/publish, backing services/secret initialization and app deployment. Each stage can bind to enterprise
prerequisites instead of creating them. Do not require an image in a registry before the registry can be created.
An app image digest resolves at deployment-plan time, not before bootstrap.

Native command choreography behind the goals:

| Target | Validate / preview | Approved operations and readiness |
|---|---|---|
| Docker | `docker compose -f infra\compose.yaml config --quiet`; `docker compose --dry-run -p orders-dev -f infra\compose.yaml up -d` | After image build, `docker compose -p orders-dev -f infra\compose.yaml up -d --wait`. Inspect app health and make a real HTTP readiness request. `config` alone proves neither external existence nor readiness; dry-run is a simulation. |
| GCP | Inspect selected resources through `gcloud ... describe` and compare normalized owned fields. Use service `validateOnly` APIs where supported; no universal cross-service native plan exists | Execute the approved native create/narrow-update operations, poll operation IDs, then deploy the reference-only Cloud Run service definition and check readiness with authorized private-network identity. Cloud Run create `validateOnly=true` does not validate SQL/network/topic changes or simulate an entire deployment. |
| Azure | `az bicep build --file infra\main.bicep`; `az deployment group what-if --resource-group <group> --template-file infra\main.bicep` | `az deployment group create --resource-group <group> --template-file infra\main.bicep --mode Incremental` after approval. Re-render the deployment with the published image digest, wait for revision/probes, check readiness privately. Subscription bootstrap uses a separately scoped template. |
| AWS | `aws cloudformation validate-template --template-body file://infra/template.json`; create and inspect a named change set with CLI | Execute the approved change set, wait for stack/task stability, then readiness from the permitted route. Registry/bootstrap and app stacks have distinct ownership. Use reference-only task definitions within the owned stack rather than a second ad-hoc owner. |

`file://` above is AWS CLI URI syntax, not a host path. None of these commands was executed against an environment
in this spike. Image build uses an operator-selected local Docker or existing CI build service; packaging must not
silently add Jib, a buildpack builder or a new remote build service. Provider-native templates own the app revision
where used; avoid ad-hoc ECS/Container Apps updates that drift from their owning stack/template.

## 5. Lifecycle, state, ownership and failure semantics

| Concern | Required behavior |
|---|---|
| Plan accuracy | Record `offline`, `simulated`, `provider-validated` or `observed` per operation; list unverified assumptions. Treat unknown/replacement/destructive changes as blocked until separately approved. GCP/Compose simulations are not Terraform-equivalent plans. |
| Approval | Bind immutable plan digest to input manifest, provider/account/region, tool/template versions, image digest, observed resource versions and expiry. Reject stale or changed plans. Re-observe before writes; narrow GCP updates use resource versions/ETags where supported. No raw shell string interpolation. |
| Native GCP limitation | Initially support creates and narrowly defined mutable compute/config updates. Backing-service replacement/destructive mutation without a reliable precondition is unsupported, not guessed. A failed `gcloud` operation never switches engines. |
| Ownership | Journal exact provider IDs plus deployment ID and configuration digest; tags/labels alone do not prove ownership. Never adopt an unjournaled resource or edit an existing binding. Externally owned resources and children are excluded from teardown. |
| Idempotency | Stable logical IDs, provider observation and operation IDs, not blind command reruns. If create times out after provider success, reconcile using journal/operation evidence; uncertain ownership requires operator resolution, never takeover. |
| Concurrency | One writer per target/account/deployment with an OS lock for local execution or an atomic shared lease for distributed CI. If no suitable shared store is configured, allow only a serialized local/single-pipeline mode and refuse concurrent/distributed apply. CloudFormation stack locking does not replace shared-contract coordination. |
| State and drift | Reference-only journal outside build/distribution outputs, encrypted/access-controlled storage for shared CI, integrity/version checks and audited access. Record progress before/after each operation. Compare observed mutable fields before reapply; do not automatically "repair" external drift. |
| Partial failure | Stop dependent operations, retain known progress, return nonzero with redacted operation IDs and actionable recovery. Re-plan to resume. No broad delete on error. Native stack rollback behavior must be surfaced; configure retention and explicit rollback mode before approval, not after data is lost. |
| Deletion | Separate delete plan/approval, reverse dependency order for owned IDs only. Default retain databases/volumes/secrets/backups; reject replacement unless explicitly approved. No `compose down --volumes`, shared resource-group/project/VPC deletion, or wildcard cleanup. |
| Azure-specific | `existing` is a reference, not adoption. Incremental deployment avoids deleting omitted external resources but still reapplies all properties of resources declared as managed. Never declare a shared VNet merely to add one app subnet. No complete-mode deployment. Remove owned resources through reviewed exact-ID operations, not resource-group deletion. |
| AWS-specific | Data resources require both `DeletionPolicy: Retain` and `UpdateReplacePolicy: Retain` where applicable, plus service deletion protection. Validate replacements in change sets. Retained resources still cost money and require an explicit future management decision. |
| Cost | Show selected region/SKU/count, min replicas, storage/retention, networking/NAT/endpoints, registry/build/secret costs and retained resources. If no live pricing is available say `unknown`, never zero or free. Budgets/quotas are safeguards, not cost guarantees. |

## 6. Threat model and secret lifecycle

Protected assets: bootstrap credentials, runtime identities, database/broker passwords, signing keys, application
data, secret versions and operation history. Threats: a repository reader, CI artifact/log reader, another local
user/process, compromised app/container/image, over-privileged deployer, malicious configuration or template, and
concurrent/stale operations. Host root, Docker daemon access, cloud administrators and a deployer allowed to replace
app code can generally obtain runtime secrets; do not promise protection from those principals.

Separate bootstrap (grant resource creation/trust), deploy (operate selected app resources/pass exact runtime role),
runtime (read only selected secrets/services), and cleanup (delete exact owned IDs). An enterprise deployer normally
does not enable APIs, edit shared IAM or read existing secret values. Incomplete permission checks are reported as
such; never grant Owner/Contributor/Administrator automatically to make a plan pass.

| Target | Initial and runtime identity | Creation/storage/injection | Rotation and cleanup |
|---|---|---|---|
| Docker | Host Docker authorization; app non-root where supported; registry credential helper | Existing protected file path or CSPRNG-created file outside repo/build outputs. Restrict POSIX permissions or Windows ACL to owner before write, reject symlinks/insecure parents, encrypted host storage/backups. Compose file mount only into required Linux containers; Spring `configtree:`/image `_FILE` input. Do not assume Swarm external secrets exist in ordinary Compose | Coordinated DB credential change plus app restart/reload, not just file replacement. Retain secret with retained data; cleanup temporary staging files and handles. Fail if ACL enforcement is unavailable; Docker bind-mount uid/gid settings alone do not protect the host file |
| GCP | Developer login or CI federation/impersonation, no exported long-lived service-account key; dedicated Cloud Run service identity | Secret Manager version refs with per-secret accessor for runtime. Prefer verified IAM DB authentication when client token renewal is supported; otherwise a narrowly scoped initializer generates in memory and writes via protected API/stdin channels to owned DB user and secret version. Cloud SQL user API accepts a request body; Secret Manager `addVersion` accepts payload without echoing the secret body. No password CLI argument | Mounted secret values can change on read, but Spring/config/client pools do not necessarily reload; pin versions and roll a tested revision unless explicit reload is implemented. Env secret values resolve at startup; pin their version. Never rotate existing external secrets. Retain versions until consumers/data retention permit explicit revocation |
| Azure | Interactive login or CI workload federation; managed runtime identity with scoped Key Vault access | Existing Key Vault URI, or protected initializer writes generated secret via safe body/file channel with output suppressed. Bicep secure parameters/Key Vault references for provisioning; managed identity Key Vault refs for runtime. Template-deployment access on an existing vault must already be approved; never enable it silently | Secret changes do not inherently create a revision. Versioned reference plus explicit rollout is the deterministic path; unversioned Key Vault behavior must be separately tested. Exclude `listSecrets` actions where possible; secret-use/code-deploy authority is itself sensitive. Do not remove external versions/access policies |
| AWS | SSO/STS assumed role or CI federation; distinguish ECS execution role (image/secret injection) from task role (app AWS APIs) | RDS-managed master secret for supported bootstrap, never master credentials as app runtime identity. Private bootstrap job creates least-privilege app DB role/grants and its owned secret. ECS task definition uses secret ARNs; execution role gets exact secret/KMS access. Direct runtime fetch, if selected, uses task role instead | Env injection resolves only when task starts; rotate DB + secret in coordinated order, launch fresh tasks, verify readiness before retiring old version. Use recovery windows/retention; account for RDS deleting its managed master secret with DB deletion. No external secret rotation or deletion |

Creation of a secret *container* is not creation of a credential. Initializers must initialize the real DB/app user,
not just store a random disconnected string. Journal only resource/version IDs and initialization stage; if the DB
and secret writes cannot complete atomically, block app deploy, preserve any necessary owned secret version safely
and reconcile/retry without printing/regenerating credentials blindly. Database schema-owner/Flyway permissions and
normal app permissions must be explicitly chosen, not accidentally inherited from a master account.

Secret values never appear in source, manifests, rendered templates, jars, plan/journal fields, process arguments,
environment-based provisioning parameters, outputs or uploaded diagnostics. Runtime environment injection is a
documented provider-specific exposure, not a guarantee of invisible secrets. Prefer file references where supported.
Provider helpers must capture/sanitize both stdout and stderr, using allowlisted error codes/operation IDs, because
even a failed CLI/API can echo request data. Disable HTTP wire/debug logs, shell tracing and automatic heap/core dump
artifacts for secret operations. Do not log full CLI environments/headers/responses or grant actuator/env access.
Use argv-based process execution and fixed HTTPS provider endpoints; never send a token to a user-supplied endpoint.

Prefer provider generation/federation, then private in-memory/stdin transport. If a CLI requires a file, create an
owner-only file on protected storage outside the checkout, reject links, close/delete it on success and failure,
and exclude it from CI caches/artifacts/backups. Deletion is not secure erasure on SSDs: storage encryption and
retention/access controls are required. Provider state/deployment histories/backups also need access/retention review;
marking a parameter "sensitive" does not prevent state retention. If a tool cannot meet transport/redaction rules,
fail that operation explicitly rather than passing a password as an argument or claiming a safe default.

## 7. Paper scenarios and implementation validation

These are deterministic design walkthroughs, **not executed plans**:

| Case | Expected proposed operations | Rejected behavior / later verification |
|---|---|---|
| Enterprise reuse | Existing project/group/account, network, registry, compute environment, identity, DB, broker, secret refs; create only named app service/revision | No shared-resource creates, IAM mutation, secret read/copy or bootstrap admin requirement. CI fake adapter asserts exact ID set; runtime network/readiness remains a future environment check |
| Mixed | Same bindings but explicitly create an app-owned PostgreSQL resource, private connection, app DB role and secret container/version; app references their outputs | No edits to shared network policy unless separately declared/authorized; no public fallback; retained data/secret excluded from delete set. Fake failures after each stage assert no external cleanup |
| Clean slate | Explicitly authorize bootstrap container/project/group + identity/network/registry, selected backing services, credentials initialization, image publication, app revision and health wiring | Account/billing/trust remain prerequisites. Missing rights/quota/policy produce nonzero blocked stage; no broad role grant or replacement |
| Missing/incompatible binding | Read-only preflight failure with exact logical resource and allowed diagnostic | No create fallback, secret dump, database API substitution or weakening TLS/ingress |
| Readiness failure | Revision/task failure reported after timeout; preserve data and operation journal, keep previous serving revision where provider supports it | No "ready" based only on resource creation, TCP port or provider stable state; no rollback deleting persisted data |

Implementation verification is staged, not a requirement to access a nonexistent environment in this spike:

1. TASK-439: unit/golden tests for manifest validation, native default, missing optional Terraform tool, no
   compile-time side effects, ownership, stale approvals/leases, collision handling and failure recovery. Fake CLI
   scripts/HTTP responses cover secret echo on both stdout/stderr and token/header failures; scan raw/base64/escaped
   synthetic values in logs/artifacts/journals and inspect invocation arguments.
2. TASK-440: add focused Linux CI Docker job using permitted, pinned images. Test real Compose config/dry-run and
   healthy app/PostgreSQL path, external network/DB fixtures and mixed owned DB, missing refs, app failure, repeat run,
   credential rotation, retention and teardown ownership. No cloud credentials needed. Existing placeholder fixtures
   are not runnable app proof and must be replaced for this job.
3. TASK-441/442/443: offline command/template tests and provider-shaped response fixtures, then explicitly authorized
   sandbox native preview/contract/smoke tests when one is available. Label skipped cloud tests honestly; do not
   claim live service compatibility based on fake responses or template compilation.
4. On this workstation no image/helper pull/start outside `crazcoresupwep004.azurecr.io/`; CI must document its image
   policy and credentials, pin helper images too, never upload secrets or full environment logs. Cleanup is scoped
   to exact test-owned resources; parallel runs have independent project/deployment IDs.

## 8. Backlog and delivery

TASK-439 owns the shared contract/Maven tooling and secret/ownership test harness. TASK-440 owns Docker and CI runtime
validation. TASK-441/442/443 own GCP/Azure/AWS vertical slices, native defaults, capability gates and provider-specific
evidence. TASK-444 removed unused legacy Terraform independently of those providers. TASK-438's legacy hardening
is superseded by removal, not implemented. TASK-119/120/182 are closed as superseded proposals, not delivered providers.

No new annotations or runtime/public module behavior changes in this spike. Therefore no application recipe,
cheat-sheet entry, generated agent context or executable benchmark is introduced for a nonexistent feature. Provider
implementation tasks require those changes alongside their released contracts. An optional Terraform adapter is
future opt-in scope, not a hidden default or a precondition to finish any native provider.

## 9. Sources and limits

Official references consulted on 2026-11-30:

- [Compose CLI and dry-run](https://docs.docker.com/reference/cli/docker/compose/),
  [Compose secrets](https://docs.docker.com/compose/how-tos/use-secrets/),
  [Compose secret sources](https://docs.docker.com/reference/compose-file/secrets/).
- [Cloud Run create / validateOnly](https://docs.cloud.google.com/run/docs/reference/rest/v2/projects.locations.services/create),
  [Cloud Run deployment](https://docs.cloud.google.com/run/docs/deploying),
  [Cloud Run secrets](https://docs.cloud.google.com/run/docs/configuring/services/secrets),
  [GCP federation](https://docs.cloud.google.com/iam/docs/workload-identity-federation),
  [Cloud SQL IAM authentication](https://docs.cloud.google.com/sql/docs/postgres/iam-authentication),
  [Cloud SQL user insert](https://docs.cloud.google.com/sql/docs/postgres/admin-api/rest/v1/users/insert),
  [Secret Manager addVersion](https://docs.cloud.google.com/secret-manager/docs/reference/rest/v1/projects.secrets/addVersion).
- [GCP managed Kafka](https://docs.cloud.google.com/managed-service-for-apache-kafka/docs/overview),
  [Infra Manager (optional Terraform)](https://docs.cloud.google.com/infrastructure-manager/docs/overview).
- [Azure existing resources](https://learn.microsoft.com/en-us/azure/azure-resource-manager/bicep/existing-resource),
  [What-if and permission/analysis limits](https://learn.microsoft.com/en-us/azure/azure-resource-manager/bicep/deploy-what-if),
  [Deployment modes](https://learn.microsoft.com/en-us/azure/azure-resource-manager/templates/deployment-modes),
  [Key Vault deployment parameters](https://learn.microsoft.com/en-us/azure/azure-resource-manager/bicep/key-vault-parameter),
  [Container Apps secrets](https://learn.microsoft.com/en-us/azure/container-apps/manage-secrets),
  [Health probes](https://learn.microsoft.com/en-us/azure/container-apps/health-probes).
- [CloudFormation change sets](https://docs.aws.amazon.com/AWSCloudFormation/latest/UserGuide/using-cfn-updating-stacks-changesets.html),
  [DeletionPolicy](https://docs.aws.amazon.com/AWSCloudFormation/latest/TemplateReference/aws-attribute-deletionpolicy.html),
  [UpdateReplacePolicy](https://docs.aws.amazon.com/AWSCloudFormation/latest/TemplateReference/aws-attribute-updatereplacepolicy.html),
  [ECS secret injection](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/secrets-envvar-secrets-manager.html),
  [STS credentials](https://docs.aws.amazon.com/IAM/latest/UserGuide/id_credentials_temp.html),
  [RDS managed master secrets](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/rds-secrets-manager.html).
- Compatibility research: [Firestore MongoDB differences](https://docs.cloud.google.com/firestore/mongodb-compatibility/docs/behavior-differences),
  [Cosmos MongoDB feature support](https://learn.microsoft.com/en-us/azure/cosmos-db/mongodb/feature-support-60),
  [DocumentDB differences](https://docs.aws.amazon.com/documentdb/latest/developerguide/functional-differences.html),
  [Event Hubs Kafka support](https://learn.microsoft.com/en-us/azure/event-hubs/azure-event-hubs-apache-kafka-overview).

Azure what-if requires deployment-level permissions for full validation and can leave changes unanalyzed; it is not
a read-only permission oracle or a complete safety proof. AWS change sets can still fail at execution. GCP service
validation is local to the API, not transactional planning. These limits are implementation constraints rather than
unresolved product choices or reasons to default to Terraform. Theoretical feasibility is established to the extent
of these documented surfaces; operational correctness remains for provider implementation and CI/sandbox validation.
