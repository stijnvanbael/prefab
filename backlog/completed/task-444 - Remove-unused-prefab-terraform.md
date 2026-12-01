---
id: task-444
title: Remove unused prefab-terraform
status: Done
assignee: []
created_date: '2026-11-30 18:00'
updated_date: '2026-12-01 17:40'
labels:
  - infrastructure
  - cleanup
milestone: m-10
dependencies: []
priority: high
type: feature
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Remove the unused legacy `prefab-terraform` module and compile-time plugin, as confirmed by the owner during
TASK-437. No migration, ownership transfer, compatibility shim, deprecation period or replacement-provider
availability is required. This supersedes TASK-438's legacy security hardening and TASK-182's plugin extraction,
not by fixing/retaining the unsafe generator but by removing it. Do not implement providers in this cleanup.
The [final spike design](../prototypes/task-437/findings.md) and ADR-019 keep any future Terraform adapter explicitly
opt-in and unrelated to the old compiler plugin.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Remove terraform/ sources, fixtures/tests, processor SPI registration and prefab-terraform reactor/artifact/dependency references; no build path loads the old generator.
- [x] #2 Review root/child POMs, CI affected-module selection, release/publishing/bundle configuration and downstream fixtures/examples for references; focused checks cover every changed consumer. Do not blindly run unrelated full-reactor tests.
- [x] #3 Remove obsolete active guidance from module/extension-point docs and any recipe/cheat-sheet/benchmark/generated context that advertises the old artifact. Preserve historical completed tasks/ADRs as history and add an accurate removal note; do not advertise unimplemented replacements as released.
- [x] #4 No migration tool, staged warning, security-hardening prerequisite, existing-state import or dependency on TASK-439/440/441/442/443 is introduced. Existing external files/resources are not touched.
- [x] #5 Review living-document obligations for this removal: update affected entries/recipes/benchmarks if present, or record their absence with evidence; verify focused documentation/release/module-selection contracts.
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 Focused reactor/consumer/build-selection/release checks pass and ordinary compilation no longer discovers the legacy SPI.
- [x] #2 Active documentation has no obsolete recommendation; public removal is described without a nonexistent migration obligation.
<!-- DOD:END -->

## Implementation Notes

- Removed `terraform/` sources, SPI registration, fixtures/tests, the root reactor and dependency-management entries, the Central artifact allowlist entry, and the Dependabot directory.
- Removed obsolete infrastructure-plugin claims from active module, extension-point, event, and generated-artifact guidance; updated the contributor tree and DevOps skill. The module guide, milestone, and TASK-437 design now state the removal is complete and no replacement provider is included.
- Recorded the public artifact removal in the Unreleased breaking-changes section.
- CI selection was reviewed: `.github/scripts/ci_plan.py` derives its module graph from the root reactor POM, and its tests verify release-manifest parity. Root POM changes intentionally select full verification; an unrecognized deleted `terraform/` path also fails closed to full verification. No CI selector code change is needed.
- No Terraform reference exists in `backlog/docs/agent-cheat-sheet.md`, recipes, benchmark tasks, or benchmark context files. Historical completed tasks and ADR-019 remain unchanged.
- Removal does not add migration, compatibility, deprecation, security-hardening, or replacement-provider prerequisites; existing external files/resources are unaffected.
- Verification passed: 22 CI-selection tests; all 5 recipe/workspace documentation tests; release flow and release-bundle guard tests; full 30-module `mvn -DskipTests -Dgpg.skip=true install`. No Testcontainers-backed tests were needed or run.
