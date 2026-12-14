---
id: decision-035
title: One plugin declaration for the Prefab Maven build
date: '2026-12-14'
status: accepted
related_tasks:
  - TASK-502
  - TASK-378
---

## Context

Besides its dependencies, an application needed two pieces of hand-written build configuration that no guide showed:
`annotationProcessors` on the compiler plugin (JDK 23 and later no longer run a processor that is only on the class path)
and `build-helper-maven-plugin` adding `target/prefab-test-sources` as a test source root. The processor also
hard-coded `target/` for those sources, so another `project.build.directory` lost the generated test helpers.

## Decision

- **A goal `configure` of `prefab-maven-plugin`, bound to `initialize`, replaces both.** It cannot edit the compiler
  plugin's configuration (the execution plan is calculated before any goal runs), so it uses what the compiler plugin reads
  lazily: it sets the project property `maven.compiler.proc=full` (unless the project sets it) and adds the test source root
  to the project. A property the project or the command line sets, and a `<proc>` in the compiler configuration, win.
- **The processor finds the build directory itself** (`BuildLayout`): the parent of a class output named `classes` or
  `test-classes`, otherwise `target` in the module. The goal therefore passes nothing. `-Aprefab.testSources.dir` overrides
  the test-source directory for a build outside Maven's layout. The name differs from the one first proposed because javac
  refuses a hyphen in an option key.
- **No bundle of conventions beyond that.** The goal has no parameters: opting out is not declaring it, and the old
  configuration keeps working, so nothing is deprecated.
- **A project checks the claim**: `maven-plugin/integration-tests/minimal-application` has only the documented build
  section and a test that needs the generated client. It is outside the reactor, because a plugin built in the reactor
  breaks `mvn validate` (GitHub's dependency submission), and so are the examples: they keep explicit configuration. It runs on JDK 25: JDK 21 still runs class-path processors by itself and would hide a missing configuration.

## Consequences

- With `-proc:full`, every processor on the class path runs, not only Prefab's. That is javac's behaviour before JDK 23 and
  what an application with several processors expects; one that must limit them sets `<proc>` or `annotationProcessors`.
- TASK-378 (scaffolding) generates this build section instead of the two plugin configurations.
- The goal is public tooling: `BuildToolingContractTest` pins it, and `compatibility.md` lists it.
