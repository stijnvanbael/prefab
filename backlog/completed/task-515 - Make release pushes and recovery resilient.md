---
id: TASK-515
title: Make release pushes and recovery resilient
status: Done
assignee: []
created_date: '2026-12-09'
labels: [release, devops]
dependencies: []
---

## Description

Allow a dedicated release identity to bypass the configured main-branch rules and make release runs recoverable
after a partial failure without losing a version or duplicating a Maven Central publication.

## Acceptance Criteria

- [x] #1 The release workflow uses a dedicated, minimally scoped GitHub App identity, with setup documented.
- [x] #2 A rejected main push cannot create a remote release tag, and a successful main push followed by a failed tag push can be resumed.
- [x] #3 Recovery after a tag push explicitly distinguishes a confirmed published deployment from an operator-verified absence of publication.
- [x] #4 Existing publication and GitHub Release recovery remain idempotent and do not silently repeat ambiguous uploads.
- [x] #5 Focused tests cover rejection, partial pushes, reruns, and recovery safeguards.

## Analysis

The default workflow token cannot bypass protected main merely because it has contents write access. A GitHub App
must be configured as a bypass actor outside the repository. Push main before the tag so branch rejection cannot
reserve a version. On rerun, rebuild the exact release commit only when it is still the main tip. Never infer that
an upload did not happen from a failed run: require explicit operator verification before any retry.

## Implementation Notes

The workflow obtains a repository-scoped GitHub App token and renews it before GitHub operations, so long builds
and Central publication waits do not exhaust its one-hour lifetime. Repository administrators must install the
App, configure its credentials and permit its bypass in the repository rules; this cannot be established by the
workflow itself.

The release commit is pushed before the tag. A retry can rebuild an untagged release commit, or reuse a matching
local-only tag; it refuses to tag when remote main moved. Once a tag is remote, a published deployment is recovered
using its confirmed ID, while another upload requires an explicit operator-confirmed unpublished retry against the
same main commit. The CI release gate covers push failures, mismatched refs, ambiguous uploads, both recovery paths
and scoped App-token signing and error handling. This is release automation, not a public Prefab API change.
