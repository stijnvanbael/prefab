---
id: TASK-491
title: Eject Thymeleaf templates with a prefab-maven-plugin goal
status: To Do
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - thymeleaf
  - developer-experience
milestone: m-14
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Ejecting a default page means running
`java -cp <path-to-prefab-thymeleaf.jar> be.appify.prefab.thymeleaf.TemplateEjector <fully.qualified.Type> detail src/main/resources`:
the user (or agent) must locate the jar in the local repository first, and the class becomes public API surface only to
serve as a command-line entry point.

`prefab-maven-plugin` already offers `install-agent-guidance`. Add a goal, for example
`mvn prefab:eject-template -Dprefab.type=com.example.Book -Dprefab.screen=detail`, that resolves `prefab-thymeleaf` from
the project's dependencies (so the copy matches the version in use), writes to `src/main/resources` by default and
refuses to overwrite an existing override. Consider ejecting a single slot or widget as well as a whole page. Keep or
deprecate the `TemplateEjector` main class (TASK-489 decides its tier).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A `prefab-maven-plugin` goal copies the default list, detail, form or confirm page of a type into the application's resources, using the `prefab-thymeleaf` version of the project
- [ ] #2 The goal refuses to overwrite an existing override and reports what it wrote
- [ ] #3 The overrides recipe, cheat sheet entry and feature guide 7.22 use the goal instead of `java -cp`
- [ ] #4 `TemplateEjector` is either kept as a documented alternative or deprecated with a changelog entry
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
