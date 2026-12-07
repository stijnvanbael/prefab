---
id: TASK-487
title: Stabilise test containers on Podman and Windows
status: To Do
assignee: []
created_date: '2026-12-07 09:00'
updated_date: '2026-12-07 12:00'
labels:
  - test
  - bug
  - windows
  - podman
milestone: m-14
dependencies: []
priority: medium
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Reported by a developer running `prefab-test` with `prefab.test.containers=true` on **Podman, on Windows**:

- containers often keep running after the tests have finished, and
- later runs often time out waiting for a container to become available.

The suspected cause is a **stale connection**. This has not been reproduced or confirmed yet; the first step of this
task is to find the real cause, because the hypotheses below call for different fixes.

## Analysis (from the code, to be confirmed)

Relevant code: `test/src/main/java/be/appify/prefab/test/SharedTestContainers.java`, `TestContainerNameResolver`
(`removeStaleContainer`), the `*TestAutoConfiguration` classes (`persistence`, `mongodb`, `kafka`, `sns`, `pubsub`) and
`KafkaTestcontainerAutoConfiguration.ReusableNetwork`.

1. **Containers that "stay running" may be by design.** Postgres, MongoDB, Kafka, Schema Registry and LocalStack are
   created with `withReuse(true)`. When `TESTCONTAINERS_REUSE_ENABLE=true` (or `testcontainers.reuse.enable=true`) is set,
   Testcontainers deliberately keeps them, and Ryuk does not clean them up. On a developer machine that is the whole
   point, but it means a stale or half-dead container survives the run. Only Pub/Sub uses `withReuse(false)`.
2. **A running but unusable container is reused.** `SharedTestContainers.getOrStart` only checks `isRunning()` for
   containers started by this JVM. `TestContainerNameResolver.removeStaleContainer` keeps *every* container with the
   expected name and image whose state is `running`, without checking health or its port mapping. After a Podman machine
   restart, a Windows sleep/resume or a WSL network reset, a container can still be `running` while its published ports
   no longer answer. The next run reuses it and waits until the startup timeout. This fits "run into timeouts waiting to
   become available".
3. **Stale Docker client connection.** `DockerClientFactory.instance().client()` keeps one pooled connection to the
   Podman socket or named pipe for the whole JVM. If the Podman service closes an idle connection (the API service has an
   idle timeout and `podman machine` forwards the socket over SSH/npipe), the next call fails or hangs until a timeout.
   Calls made late in a run (stop, cleanup, `removeStaleContainer`, the network lookup in `ReusableNetwork`) are the most
   exposed, which would explain containers that are never stopped.
4. **Ryuk on Podman.** Testcontainers' resource reaper (Ryuk) needs the container socket mounted into the Ryuk
   container. On Podman, especially rootless or via a Windows machine, that often fails or is unreliable, so containers
   are not reaped when the JVM ends. Testcontainers documents `TESTCONTAINERS_RYUK_DISABLED` and
   `TESTCONTAINERS_RYUK_PRIVILEGED` for this. A stale Ryuk connection has the same effect as hypothesis 3.
5. **`getHost()` and port mapping under Podman machine.** The mapped host or port can differ from Docker (the VM address,
   `host.containers.internal`), so the wait strategy can poll an address that never answers.
   `TESTCONTAINERS_HOST_OVERRIDE` is the known workaround.

## Approach

- Reproduce first (a Windows + Podman machine is needed; this cannot be done in the Linux CI container). Capture the
  Testcontainers and docker-java logs (`org.testcontainers`, `com.github.dockerjava` at DEBUG) of a run that leaves a
  container behind and of a run that times out. Write the confirmed cause into this task before fixing anything.
- Candidate fixes, depending on the cause: verify that a reused container is healthy and reachable (a connect or
  wait-strategy check on the mapped port) before keeping it, and replace it if not; recreate the Docker client or
  retry once on a stale-connection failure around the calls above; make stopping the containers independent of Ryuk
  (a JVM shutdown hook plus a labelled sweep, so that containers of Prefab test runs that are not meant to be reused are
  removed); label the containers Prefab creates so they can be found and removed; raise or make configurable the startup
  timeout (see TASK-488).
- Document the supported setup: which environment variables Podman on Windows needs (`DOCKER_HOST`,
  `TESTCONTAINERS_RYUK_DISABLED`, `TESTCONTAINERS_HOST_OVERRIDE`, rootless socket path), in `backlog/docs/troubleshooting.md`
  and the test container section of `backlog/docs/configuration.md`.
- Related: TASK-356 (reused containers are matched by configuration hash, not by name) and TASK-488 (make reuse, names and
  more configurable). Fixing 356 and 487 touches the same lifecycle code; agree on one labelling scheme.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The cause of the leftover containers and of the startup timeouts is reproduced on Podman for Windows and recorded in this task (logs, versions of Podman, Testcontainers and Windows)
- [ ] #2 A container that is running but not reachable is never reused: it is detected and replaced within the normal startup time
- [ ] #3 Containers that are not meant to be reused are stopped and removed when the test run ends, also when Ryuk is unavailable or its connection went stale
- [ ] #4 A stale connection to the container engine during startup, cleanup or the network lookup is retried or recovered instead of failing or hanging until a timeout
- [ ] #5 The fix is covered by tests that run without a real Podman (for example a fake of the Docker client or container), plus a documented manual check on Podman and Windows
- [ ] #6 Supported Podman and Windows setup and its environment variables are documented in the troubleshooting guide and the test container configuration reference
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
