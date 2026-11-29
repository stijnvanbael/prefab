---
id: TASK-098
title: Build Prefab with Maven 4
status: To Do
assignee: []
created_date: '2026-03-27 20:25'
updated_date: '2026-11-29 12:00'
labels:
  - build
  - chore
dependencies: []
priority: low
ordinal: 115.966796875
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Maven 4 brings a consumer POM separate from the build POM, better reactor handling and stricter validation. Verify
that the Prefab reactor builds with Maven 4, adopt it where it simplifies the build (for example the showcase variants
of decision-007), and make sure the published artifacts remain consumable by Maven 3 and Gradle applications.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The full reactor builds and tests with Maven 4 locally and in CI, using the Maven wrapper
- [ ] #2 Published POMs (consumer POMs) are valid for Maven 3 and Gradle consumers, verified by the release bundle guard (TASK-391)
- [ ] #3 Plugins without Maven 4 support are listed with replacements or workarounds
- [ ] #4 CONTRIBUTING.md documents the required Maven version
<!-- AC:END -->
