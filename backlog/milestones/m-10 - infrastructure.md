---
id: m-10
title: "Infrastructure"
---

## Description

Bring a Prefab application from either a clean-slate environment or an existing enterprise infrastructure to a
running, reachable application with as little manual infrastructure setup as possible. Support **local Docker,
GCP, Azure and AWS** through new, opt-in infrastructure modules, provisioning missing resources and reusing existing
prerequisites for the application's selected Prefab capabilities.

The existing `prefab-terraform` module will be deprecated and replaced by these modules. **Terraform is not a
requirement** for the replacement: select tooling on capability, operational simplicity and minimal dependencies,
including external executables, SDKs and transitive application dependencies. Provider-specific dependencies must
remain isolated from applications and other providers that do not use them.

Start with TASK-437, a spike to establish feasibility, the provisioning contract and thin implementation slices.
The existing Azure (TASK-119), AWS (TASK-120) and standalone Terraform plugin (TASK-182) proposals are historical
inputs, not binding designs for this milestone; their Terraform and compile-time provisioning assumptions must be
reconciled before implementation.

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
- Provide migration/deprecation guidance for existing Terraform users without silently destroying, duplicating or
  taking ownership of their resources.

Implementation tasks must include focused verification, runnable examples and the reference docs, recipes,
cheat-sheet, benchmark and generated agent-context updates required by the living document rule.
