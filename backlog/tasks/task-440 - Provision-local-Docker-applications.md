---
id: task-440
title: Provision local Docker applications
status: To Do
assignee: []
created_date: '2026-11-30 18:00'
updated_date: '2026-11-30 18:00'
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
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Explicit commands validate configuration, show planned changes, apply only selected services and verify the configured application readiness endpoint.
- [ ] #2 Reuse-only and mixed reuse/create examples prove external networks, endpoints and secrets remain external while only explicit services/volumes are created.
- [ ] #3 Persistent volumes are protected from default teardown; destroy requires explicit approval and never removes external resources.
- [ ] #4 Secret files are never committed or printed; document OS permission requirements and Compose's file-mount/non-encrypted storage limits.
- [ ] #5 A runnable example uses approved images and records Compose version/prerequisites; no test pulls or starts images outside the permitted registry.
- [ ] #6 Reference docs, recipe, cheat-sheet entry, benchmark task and generated agent context are updated for public behavior.
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 Compose config and lifecycle tests pass; the representative app reaches readiness with permitted images.
- [ ] #2 Enterprise and mixed-mode examples and security limits are documented.
<!-- DOD:END -->
