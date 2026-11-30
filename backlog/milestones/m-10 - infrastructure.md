---
id: m-10
title: "Infrastructure"
---

## Description

Bring a Prefab application from either a clean-slate environment or an existing enterprise infrastructure to a
running, reachable application with as little manual infrastructure setup as possible. Support **local Docker,
GCP, Azure and AWS** through new, opt-in infrastructure modules, provisioning missing resources and reusing existing
prerequisites for the application's selected Prefab capabilities.

The unused `prefab-terraform` module will be removed directly in TASK-444; no migration or staged deprecation is
needed. **Terraform is opt-in, never the default**, including managed Terraform through GCP Infra Manager.
Select tooling on capability, operational simplicity and minimal dependencies,
including external executables, SDKs and transitive application dependencies. Provider-specific dependencies must
remain isolated from applications and other providers that do not use them.

TASK-437 completed the document-only feasibility spike; [ADR-019](../decisions/decision-019%20-%20Provider-native-explicit-infrastructure-provisioning.md)
and the [final investigation](../prototypes/task-437/findings.md) define the contract and implementation slices.
Defaults are Compose, native GCP CLI/API, Azure Bicep/ARM and AWS CloudFormation. Environment execution was out
of scope for the spike; Docker can be validated in CI during implementation.
The existing Azure (TASK-119), AWS (TASK-120) and standalone Terraform plugin (TASK-182) proposals are historical
inputs closed as superseded, not delivered implementations. TASK-439 defines shared tooling, TASK-440 Docker,
TASK-441/442/443 the native cloud slices; independent TASK-444 removes the legacy generator.

## Target outcomes

- Each target has a documented, repeatable path from declared prerequisites to an application that passes a health
  check, including application packaging/deployment, configuration and required backing services.
- Automate as much bootstrap as the target permits: resource containers/projects, API/provider enablement,
  networking, identities and permissions, image registries, compute, persistence, messaging and secret storage.
  Identify unavoidable manual steps such as account creation, billing, initial authorization and domain ownership;
  never disguise them as already-provisioned prerequisites.
- Provision only resources the application needs. Document provider capability gaps and service compatibility
  rather than promising identical managed services or universal production readiness.
- Plug into enterprise infrastructure where most prerequisites already exist. Allow explicit per-resource bindings
  to existing networks, registries, compute environments, backing services, identities, secret stores and
  DNS/certificates as applicable, mixed with explicitly requested application-owned additions. Validate compatibility,
  connectivity, permissions and enterprise policies without requiring clean-slate bootstrap privileges.
  Referenced resources remain externally owned: never implicitly import, modify or delete them, including during
  teardown. Missing or inaccessible bindings must fail clearly, never silently create replacements or weaken
  security. Reuse enterprise identities and secret references without copying secret values.
- Keep secrets safe throughout bootstrap, provisioning, deployment and operation: prefer short-lived/workload
  identities, least privilege and provider secret-store references; define protected local Docker secret handling.
  Never put secret values in source control, generated distributable artifacts, command arguments, logs or outputs;
  protect any sensitive provisioning state, temporary files and backups.
- Make changes explicit and reviewable, not side effects of compilation. Define repeat runs, partial-failure
  recovery, ownership of existing resources, cost visibility and safe teardown with data-retention safeguards.
- Remove the unused Terraform generator and its active documentation/build references without adding a compatibility
  layer or blocking on replacement providers. External resources, regardless of who provisioned them, remain external.

Implementation tasks must include focused verification, runnable examples and the reference docs, recipes,
cheat-sheet, benchmark and generated agent-context updates required by the living document rule.
