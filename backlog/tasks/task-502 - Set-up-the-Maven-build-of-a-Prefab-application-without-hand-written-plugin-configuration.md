---
id: TASK-502
title: Set up the Maven build of a Prefab application without hand-written plugin configuration
status: To Do
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - developer-experience
  - build
milestone: m-14
dependencies: []
priority: medium
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Besides the dependencies that modules.md shows, every application needs two pieces of build configuration that neither
getting-started.md nor modules.md mentions (only the showcase and benchmark template poms have them):

1. `maven-compiler-plugin` must name `be.appify.prefab.processor.PrefabProcessor` in `<annotationProcessors>`, because
   recent JDKs no longer run processors found on the class path implicitly;
2. `build-helper-maven-plugin` must add `target/prefab-test-sources` as a test source root, because the processor writes
   the generated test clients and assertions (`{Aggregate}Client`, `{Type}ResponseAssert`, ...) there.

`TestJavaFileWriter` and `IncrementalBuildState` also hard-code `target/`, so a project with a different
`project.build.directory` loses its test helpers.

Short term, document the complete build section in getting-started.md and modules.md and check it with a test that
builds a minimal project. Then remove the boilerplate: for example a `prefab-maven-plugin` goal bound to
`generate-test-sources` that adds the test source root and passes the output directory to the processor
(`-Aprefab.test-sources.dir`), or an equivalent mechanism. Coordinate with TASK-378 (scaffolding), which should produce
the same build section.

TASK-526 added the first lifecycle goal of `prefab-maven-plugin`, `sbom` (default phase `prepare-package`, it runs the CycloneDX
plugin through `BuildPluginManager`, see decision-033). The goals of this task should bind in the same way, so that one
plugin declaration with several `<goal>`s is the whole Prefab build section; `sbom` is the model for how a goal delegates
to another plugin: merge `MojoDescriptor.getMojoConfiguration()` into the configuration, or the delegate finds no project.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 getting-started.md and modules.md show the complete build configuration a Prefab application needs, and a test builds a minimal project from it
- [ ] #2 The generated test-source directory follows `project.build.directory` instead of a hard-coded `target/`
- [ ] #3 An application needs at most one Prefab plugin declaration, not compiler and build-helper configuration, to compile and use its generated test helpers
- [ ] #4 The cheat sheet, benchmark template and examples use the simplified setup
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
