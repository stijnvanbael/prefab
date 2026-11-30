---
id: TASK-438
title: Guard legacy GCP Terraform secret state and public access
status: Done
assignee: []
created_date: '2026-11-30 17:16'
updated_date: '2026-11-30 19:30'
labels:
  - infrastructure
  - security
milestone: m-10
dependencies: []
priority: high
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
**Closed as superseded, not implemented (2026-11-30).** The owner confirmed the legacy module was never used and
may be removed without migration. TASK-444 removes it independently of replacement delivery; hardening the unused
generator first would preserve unnecessary code. The original findings/criteria below are historical and remain
unchecked because no mitigation was implemented. There is no active migration or legacy-hardening prerequisite.

TASK-437's inventory found that the currently published `prefab-terraform` GCP generator creates a
`random_password` and a Secret Manager secret version as Terraform resources and grants broad project-level
secret accessor permissions. Its Cloud Run template unconditionally grants `allUsers` invoker access. Merely
storing the password in Secret Manager does not remove its value from Terraform state, and public access is
unsuitable as an enterprise default.

Mitigate these legacy-user risks while the module remains available and plan the migration to the replacement
modules. This task does not select or implement the new provisioning architecture. Do not copy secret values
into generated source, plans, outputs or diagnostics; a migration must not destroy managed state or resources.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Verify the actual secret/state and exposure behavior of the generated GCP templates, including the SQL user, Secret Manager version, state/plan outputs and Cloud Run IAM bindings. Record what can and cannot be fixed within the legacy Terraform module without breaking existing deployments.
- [ ] #2 Make unauthenticated Cloud Run access an explicit opt-in rather than an unconditional grant; test private-by-default output and the explicit public case. Document the migration impact for users who already depend on public access.
- [ ] #3 Scope IAM bindings to the narrowest supported resources and permissions needed by the selected capabilities, or document and fail closed for any prerequisite that cannot be granted safely. Test the generated identities and absence of unrelated permissions.
- [ ] #4 Ensure generated files and build logs contain no secret values, and document a safe workflow for generating/rotating the DB secret and protecting Terraform state, plans and backups. If protection cannot be guaranteed in the module, explicitly warn users and require a safe external secret/state workflow instead of claiming the generated secret is secure.
- [ ] #5 Add focused generator tests and update the affected reference docs, agent-facing guidance and benchmark task when public behavior changes. Do not run real cloud resources without authorization.
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Final disposition: superseded by TASK-444 following TASK-437's owner-confirmed scope. No security fix, state
migration, IAM change, public-access behavior change or deployment validation is claimed by this closure.

Tracked separately from the TASK-437 spike because this concerns users of an existing published module before
the replacement is available. The Terraform template's actual runtime/state exposure must be verified before
choosing a mitigation; no legacy behavior was changed by creating this task.
<!-- SECTION:NOTES:END -->
