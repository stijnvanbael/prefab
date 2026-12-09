---
id: TASK-526
title: Publish an SBOM and scan dependencies for vulnerabilities
status: To Do
assignee: []
created_date: '2026-12-09 12:00'
labels:
  - security
  - build
  - ci
milestone: m-15
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
AI tooling shortens the time between a published CVE and a working exploit. Prefab has Dependabot, but no
inventory of what it ships and no vulnerability gate. Applications built with Prefab inherit its dependencies and
need the same.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The release publishes a CycloneDX SBOM for every module
- [ ] #2 CI scans dependencies (for example OSV-Scanner) and fails on known high or critical vulnerabilities with a documented suppression file
- [ ] #3 `prefab-maven-plugin` offers application projects the same SBOM generation with minimal configuration (aligned with TASK-502)
- [ ] #4 `backlog/docs` describe the release artefacts and the application setup
<!-- AC:END -->
