---
id: task-440
title: Provision local Docker applications
status: To Do
assignee: []
created_date: '2026-11-30 18:00'
updated_date: '2026-11-30 19:30'
labels:
  - infrastructure
  - docker
milestone: m-10
dependencies:
  - TASK-439
priority: medium
type: feature
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Deliver the local Docker provider using the shared contract from TASK-439 and TASK-437. Support both externally
managed Docker resources and explicitly app-owned local services with persistent data. Keep Compose tooling optional
and separate from application runtime dependencies; do not treat TASK-382's in-memory test run as persistent
infrastructure.
Follow [TASK-437's design](../prototypes/task-437/findings.md); its placeholder Stack fixtures are historical,
not deployable Compose examples. Runtime verification can run in CI; the spike required no local environment.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Explicit commands run Compose config and native --dry-run, label simulation limits, show exact project/services/owned volumes and require digest-bound approval. Build/publish uses an explicitly selected pipeline; apply --wait plus a real HTTP readiness request verifies the representative application.
- [ ] #2 Reuse-only and mixed reuse/create examples prove external networks, endpoints and secrets remain external while only explicit services/volumes are created.
- [ ] #3 Persistent volumes are protected from default teardown; destroy requires explicit approval and never removes external resources.
- [ ] #4 Linux-container Compose secrets use protected host-file references, not presumed Swarm external secrets. Test owner-only POSIX permissions/Windows ACL enforcement, unsafe parent/symlink rejection, failure cleanup and no secret values in YAML/argv/logs/artifacts. Require protected/encrypted host storage; document Docker-daemon/admin and file-mount limits and image-specific _FILE support.
- [ ] #5 A runnable example uses approved images and records Compose version/prerequisites; no test pulls or starts images outside the permitted registry.
- [ ] #6 Reference docs, recipe, cheat-sheet entry, benchmark task and generated agent context are updated for public behavior.
- [ ] #7 Focused CI job uses pinned policy-approved app/service/helper images and unique deployment IDs; covers clean-slate, enterprise and mixed plans, actual readiness, repeat apply, missing binding/network/secret, app failure, credential rotation and scoped retained-volume teardown. On this workstation all pulled/started full image names must begin crazcoresupwep004.azurecr.io/; do not bypass the policy to verify.
- [ ] #8 Initialize the actual app DB role/grants with a separate scoped bootstrap credential; normal app execution never uses the PostgreSQL superuser. Define Flyway/schema-owner versus runtime permissions and recover interrupted DB/secret initialization without regenerating credentials or losing retained data.
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 Compose config and lifecycle tests pass; the representative app reaches readiness with permitted images.
- [ ] #2 Enterprise and mixed-mode examples and security limits are documented.
<!-- DOD:END -->
