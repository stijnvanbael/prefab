---
id: TASK-554
title: Start Docker after a container resume
status: Done
assignee: []
created_date: '2026-12-14 18:30'
updated_date: '2026-12-14 18:45'
labels:
  - ci
  - build
milestone: m-14
dependencies: []
references:
  - .claude/hooks/session-start.sh
  - backlog/completed/task-553 - Start-Docker-at-cloud-session-start-and-stop-asking-for-environment-updates.md
priority: medium
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
TASK-553 made the `SessionStart` hook start the Docker daemon. On a resumed session the hook reported "The Docker daemon
did not start". `/var/log/dockerd.log` said `failed to start daemon, ensure docker is not running or delete
/var/run/docker.pid: process with PID 415 is still running`.

A resumed container keeps `/var/run/docker.pid` and `docker.sock` on its disk, left by the daemon of the container
before it. The PID now belongs to another process (or to none), and dockerd refuses to start while the file exists. The
tests of TASK-553 always started from a clean stop, so they never hit it.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The hook starts Docker when a stale PID file and socket are left by a dead daemon
- [x] #2 The hook leaves a running daemon alone
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
`.claude/hooks/session-start.sh` deletes `/var/run/docker.pid` and `/var/run/docker.sock` when `pgrep -x dockerd` finds no
daemon, then runs `start-docker`. Tested in the failing state itself (stale PID 415, daemon down: up after the hook), with
a running daemon (same PID before and after), and after `kill -9` of dockerd and containerd (stale files left, up after
the hook). The pulled images survive.

`AGENTS.md` names the symptom and the manual fix.

Not done: `start-docker` itself (installed by the environment's setup script, outside this repository) has the same
weakness when run by hand after a resume. Fixing it needs a setup script change and a rebuild of the checkpoint, and the
hook already covers every session start, so it is left as it is.
<!-- SECTION:NOTES:END -->
