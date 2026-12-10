---
id: TASK-544
title: Keep the Central release bundle within the monthly file budget
status: Done
assignee: []
created_date: '2026-12-10 10:00'
updated_date: '2026-12-10 10:00'
labels:
  - devops
  - release
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
The 1.0 release bundle holds 648 files. With a budget of 1000 files per month that allows one release per month and leaves no room for an emergency hotfix. Shrink the bundle so a regular release and a hotfix fit in the same month.
<!-- SECTION:DESCRIPTION:END -->

## Analysis

Every published payload (POM, JAR, sources JAR, Javadoc JAR, test JAR) ships with a signature and checksum files. `central-publishing-maven-plugin` defaults to `checksums=all`, which adds MD5, SHA-1, SHA-256 and SHA-512, so a payload costs 6 files (payload, `.asc`, four checksums). 648 files is 108 payloads. Central only requires `.asc`, `.md5` and `.sha1`; `ReleaseBundle` already treats the SHA-2 files as optional.

Levers, in order of effort:

1. `checksums=required` drops SHA-256 and SHA-512: 4 files per payload, 648 becomes 432. One release plus a full hotfix then costs 864, under the budget.
2. Fewer published modules (merge small modules) or dropping the three `tests` classifier JARs: about 6 files per payload, and a breaking change for consumers. Not needed to meet the budget; revisit only if the module count keeps growing.
3. A hotfix could republish only the changed modules, but the Central deployment is currently one aggregated bundle and modules share one version, so this is a larger release-process change.

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The release bundle contains only the checksums Central requires (MD5 and SHA-1).
- [x] #2 The bundle guard rejects SHA-256 and SHA-512 files, so the budget cannot silently regress.
- [x] #3 A release dry run confirms the file count of the bundle.
- [x] #4 CONTRIBUTING.md explains the budget.
<!-- AC:END -->

## Implementation Notes

- Set `<checksums>required</checksums>` on `central-publishing-maven-plugin` in the root and BOM POMs (the BOM is the first reactor module and so holds the aggregated bundle).
- `ReleaseBundle` no longer allows `.sha256` / `.sha512`, so a regression fails the release guard; `ReleaseBundleTest` covers it.
- Release dry run of 1.1.0: 436 files for 109 payloads (was 6 per payload, about 654). The bundle holds exactly the 28 artifacts of `release/central-artifacts.txt`; showcases, the benchmark, api-boundary and integration-test modules are not in it (their Central plugin execution is disabled or `maven.deploy.skip` is set).
- With 436 files a release plus a full hotfix is 872, under 1000. Merging modules or dropping the `tests` JARs would save about 6 files per payload but is a breaking change and was not needed.
- Internal release tooling change: no public behaviour change, so no cheat sheet, recipe, benchmark or upgrade recipe updates.
