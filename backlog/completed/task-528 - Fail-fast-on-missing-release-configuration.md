---
id: TASK-528
title: Fail fast on missing release configuration
status: Done
assignee: []
created_date: '2026-12-10'
labels: [release, devops]
dependencies: []
---

## Description

The Release workflow publishes to Maven Central with the repository secrets `CENTRAL_USERNAME`, `CENTRAL_PASSWORD`,
`GPG_PRIVATE_KEY` and `GPG_PASSPHRASE`, and pushes with a GitHub App. A missing value surfaced only as an obscure
failure of a later step, and the four publishing secrets were not documented by name.

## Acceptance Criteria

<!-- AC:BEGIN -->
- [x] #1 The workflow stops before any other step and names each missing secret or variable.
- [x] #2 `setup-java` is configured without deprecated inputs.
- [x] #3 The publishing secrets are documented in `CONTRIBUTING.md`.
<!-- AC:END -->

## Implementation Notes

`release.sh` needed no change: it already uploads to Central with the token passed as `MAVEN_USERNAME` and
`MAVEN_PASSWORD`. The repository variable `RELEASE_APP_ID` was not set when this task was done; setting it is a
repository administration step. Release automation only, so no public Prefab behaviour changes.
