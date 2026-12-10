---
id: TASK-529
title: Verify release documentation artifacts for every module
status: Done
assignee: []
created_date: '2026-12-10'
labels: [release, devops]
dependencies: []
priority: high
---

## Description
<!-- SECTION:DESCRIPTION:BEGIN -->
The 1.0 release failed when Javadoc ran on the PostgreSQL starter, which contains only package documentation.
Ensure both starters and all other published modules produce the documentation artifacts required by Central.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Both dependency-only starters produce meaningful Javadoc and source JARs without adding a public API.
- [x] #2 Every published JAR has source and Javadoc artifacts in a release-profile build.
- [x] #3 CI checks release-profile artifact generation without executing container-backed tests or publishing.
<!-- AC:END -->

## Analysis
<!-- SECTION:ANALYSIS:BEGIN -->
JDK 21 Javadoc rejects a package-info-only source tree, even when package visibility is enabled. Both starters have
this shape. The release manifest requires sources and Javadoc for every published JAR, and the normal development
profile skips both. Verify the actual release-profile reactor outputs rather than assuming POM declarations suffice.
<!-- SECTION:ANALYSIS:END -->

## Implementation Notes
<!-- SECTION:NOTES:BEGIN -->
The starters attach a documentation index at package time instead of calling Javadoc; their source JAR still contains
the package documentation. REST and Rewrite did not declare source or Javadoc plugins and now inherit both attachments.
CI builds affected modules with the development profile disabled, and release-related changes additionally verify all
manifest-listed source and Javadoc JARs from a clean full-reactor build. Attachment order places the new artifacts
before the signing execution. No public API or generated behavior changes.

A clean JDK 21 release-profile verify succeeded for all 39 modules with test execution and GPG signing skipped; the
artifact checker accepted every published JAR. All 34 CI Python tests passed. Container-backed tests were not run in
accordance with the local container policy. Actual Central signing and upload were not exercised locally.
<!-- SECTION:NOTES:END -->
