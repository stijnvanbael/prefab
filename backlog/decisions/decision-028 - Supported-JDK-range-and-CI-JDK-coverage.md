---
id: decision-028
title: Supported JDK range and which JDKs CI verifies
date: '2026-12-10'
status: accepted
related_tasks:
  - TASK-538
  - TASK-540
---

## Context

`maven.compiler.release` is 21, so the bytecode and the API level of every published artifact are Java 21. AGENTS.md
names Java 25 as the language target for contributors. Applications that use Prefab run the annotation processor in
their own compiler and the runtime on their own JDK, which can be any JDK from 21 up. JDK-specific breakage (for
example the disallowed dynamic agents that Mockito needs, TASK-537) is seen by users when nothing in CI runs on that JDK.

## Decision

- **Supported range: JDK 21 and every newer JDK, up to the latest LTS (25).** Java 21 is the minimum and decides the
  language level and the API of the code; code for Java 22+ features is not accepted in published modules.
- **Required check (`build`): JDK 25.** Every `Verify <group>` job, the contract jobs and the release dry run run on
  JDK 25, so a problem of a newer JDK is seen first.
- **JDK 21 is covered in two places:** the cache job (`Warm the Maven cache`) compiles and packages the whole reactor
  on JDK 21, and the job `Test the annotation processor on JDK 21` runs the processor tests on it, because the
  processor runs inside the compiler of every application. That job is not part of `build`, so it never holds up
  or blocks the required check; it runs beside the verify jobs and takes about as long as the shortest of them.
- **The release workflow builds on JDK 21**, so published artifacts come from the minimum toolchain.
- Not verified, on purpose: the container-backed modules and the showcase on JDK 21. They only use the JDK through the
  libraries, and the compile on JDK 21 plus the JDK 25 tests make a JDK 21-only failure unlikely. Revisit when one
  shows up.

## Consequences

- A change that breaks only on JDK 21 fails the extra job, not the required check; a reviewer reads the red job. Make it
  required when it has proved stable.
- Moving the minimum to a higher JDK changes `maven.compiler.release`, this decision and the job name together.
