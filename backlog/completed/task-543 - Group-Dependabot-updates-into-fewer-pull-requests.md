---
id: TASK-543
title: Group Dependabot updates into fewer pull requests
status: Done
assignee: []
created_date: '2026-12-10 09:00'
updated_date: '2026-12-10 09:00'
labels:
  - devops
  - dependencies
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Dependabot opens too many pull requests, and each one runs CI. Group updates so a weekly run produces a handful of pull requests instead of one per dependency.
<!-- SECTION:DESCRIPTION:END -->

## Analysis

TASK-336 grouped Maven minor/patch updates with `group-by: dependency-name`. That option creates one pull request per dependency (spanning directories), so it did not reduce the number of pull requests. Major updates were left ungrouped, so each produced its own pull request too.

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 All Maven minor and patch updates across every directory land in a single pull request.
- [x] #2 Maven major updates share one separate pull request, so riskier upgrades can be reviewed apart from routine ones.
- [x] #3 GitHub Actions updates stay in a single pull request.
- [x] #4 Open pull request limits match the number of groups so the backlog of PRs cannot grow.
<!-- AC:END -->

## Implementation Notes

- Removed `group-by: dependency-name` from `maven-minor-patch`, so the group is one PR for all directories.
- Added a `maven-major` group; majors that previously produced one PR each now share one.
- Lowered `open-pull-requests-limit` to 3 (Maven) and 2 (GitHub Actions). Grouped updates count as one PR each, and the limit leaves room for security updates, which Dependabot raises separately.
- If one dependency in a grouped PR breaks CI, ignore or pin it with an `ignore` entry rather than splitting the groups again.
- Internal tooling change only: no public behaviour change, so no cheat sheet, recipe, benchmark or upgrade recipe updates.
