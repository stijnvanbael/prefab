---
id: TASK-502
title: Set up the Maven build of a Prefab application without hand-written plugin configuration
status: Done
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
- [x] #1 getting-started.md and modules.md show the complete build configuration a Prefab application needs, and a test builds a minimal project from it
- [x] #2 The generated test-source directory follows `project.build.directory` instead of a hard-coded `target/`
- [x] #3 An application needs at most one Prefab plugin declaration, not compiler and build-helper configuration, to compile and use its generated test helpers
- [x] #4 The cheat sheet, benchmark template and examples use the simplified setup
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [x] #1 All acceptance criteria are tested
- [x] #2 The build is green
- [x] #3 Code is clean (refactored)
<!-- DOD:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
1. **How the build section shrank to one declaration.** A Maven goal cannot edit another plugin's configuration (the
   execution plan is calculated before any goal runs), but the compiler plugin reads `proc` from the property
   `maven.compiler.proc` when it runs, and `testCompileSourceRoots` from the project. So the new goal `prefab:configure`
   (default phase `initialize`, no parameters) sets `maven.compiler.proc=full` unless the project sets it, and adds
   `${project.build.directory}/prefab-test-sources` as a test source root. `-proc:full` makes javac run the processor from
   the `provided` dependency, which replaces `annotationProcessors`. The goal does not delegate to another plugin, so it
   needs none of the `BuildPluginManager` machinery of `sbom`.
2. **The option name of the task is not valid.** `-Aprefab.test-sources.dir` is rejected by javac (an option key is a
   dot-separated sequence of identifiers, so no hyphen). The option is `prefab.testSources.dir`, in the style of
   `prefab.events.baselineDir`. The mojo does not need to pass it: the processor derives the directory from the class
   output (new `BuildLayout`), which Maven puts in `${project.build.directory}/classes`, whatever the build directory is.
   Precedence: option, then the parent of a class output named `classes` or `test-classes`, then `<module root>/target`
   (IDE builds, in-memory compilations). `TestJavaFileWriter` and `IncrementalBuildState` use it, and so do the
   incremental indexes and the inventory, so nothing creates a stray `target/` next to another build directory. A
   module whose sources are copied elsewhere (the showcase variants) now writes the helpers into its own build directory
   instead of `target/showcase/target`.
3. **Verified on JDK 25**, where the problem exists (JDK 21 still runs class-path processors implicitly, which hides it):
   the project `maven-plugin/integration-tests/minimal-application` builds an application with exactly the documented
   build section and a test that uses the generated `NoteClient`; with the goal replaced by `sbom` the same build fails with
   `cannot find symbol NoteClient`. `TestSourcesLocationTest` compiles with a class output under a non-default build
   directory and with the option. The showcase variants keep build-helper, now pointing at their own
   `${project.build.directory}/prefab-test-sources`.
4. **Why no reactor module uses the plugin.** The first version put the minimal application and the showcase, variants and
   `event-only` in the reactor with the goal declared. GitHub's automatic dependency submission (`submit-maven`) runs
   `mvn validate` on a fresh checkout, and a plugin built in the same reactor does not exist yet at that point
   (`Could not find artifact prefab-maven-plugin`), so the check failed and the dependency graph would have been lost. The
   minimal application is therefore a standalone project (version passed as `-Dprefab.version`, so no snapshot string
   breaks `release.sh`), built by a step of the `tooling` CI group after installing the plugin and its dependencies.
   The examples keep their explicit configuration for the same reason; the benchmark template, which is not in the reactor,
   uses the goal. `dependabot.yml` lists the project. A change to the processor alone does not run that step.
5. **Docs.** `getting-started.md` (new "Maven build configuration"), `modules.md` snippet and table, `generated-artefacts.md`
   (test source directory, 6.15), `configuration.md` (option), `compatibility.md`, cheat sheet row, CHANGELOG, benchmark
   description.

Deliberately not done: no new recipe (the intent is build configuration with no build-verified Java example to link; the cheat
sheet row carries the instruction; TASK-378 should generate the same section) and no new benchmark task. A dedicated task
needs a starter `pom.xml` without the plugin, and `reference/` is copied unrendered while the template placeholders
(`@@...@@`) only exist in the starter, so it would hard-code versions. Instead the benchmark template uses the goal (every task
builds with it, `WorkspaceFactoryTest` pins it) and `testing-integration-tests` now asks for the generated test client.
The old setup (`annotationProcessors` and build-helper) keeps working, so there is no breaking change or upgrade recipe.
Environment cache key updated to `poms=6ff6bfcef3c2` with `update_environment`.
<!-- SECTION:NOTES:END -->
