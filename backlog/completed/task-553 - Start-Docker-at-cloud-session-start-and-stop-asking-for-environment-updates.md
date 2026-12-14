---
id: TASK-553
title: Start Docker at cloud session start and stop asking for environment updates
status: Done
assignee: []
created_date: '2026-12-14 17:30'
updated_date: '2026-12-14 17:55'
labels:
  - ci
  - build
  - documentation
milestone: m-14
dependencies: []
references:
  - .claude/hooks/session-start.sh
  - AGENTS.md
  - backlog/completed/task-499 - Publish-configuration-metadata-for-prefab-properties-and-warn-about-unknown-ones.md
priority: medium
type: bug
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Two symptoms in cloud sessions after the environment cache of PR #424:

1. Sessions reported "Docker wasn't available" and left the container-backed tests to CI (for example TASK-502).
2. Nearly every session that touched a `pom.xml` asked the owner to approve an `update_environment` call.

Cause of 1: the daemon is not running when a session starts. The setup script stops the daemon it used to pull the test
images and a restarted container does not bring it back. `start-docker` existed but only `AGENTS.md` step 3 of the old
cache section mentioned it, as a footnote. Docker itself works: with the daemon up, `JdbcRangeQueryExecutorTest` ran 12
tests against `postgres:18.6-alpine`.

Cause of 2: `AGENTS.md` told every pom change to bump the `# Cache key: poms=<hash>` line of the setup script. Since
TASK-499 the `SessionStart` hook refreshes `~/.m2` by itself, so the bump no longer bought anything, and each one cost
an approval card and a rebuild of the environment checkpoint (about 5 minutes).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A cloud session starts with the Docker daemon running when the environment provides `start-docker`
- [x] #2 A pom change needs no change to the environment
- [x] #3 `AGENTS.md` tells a session to start Docker instead of leaving container-backed tests to CI
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
`.claude/hooks/session-start.sh` runs `setsid start-docker` first, before the pom hash check that exits early. It is a
no-op outside cloud sessions and where `start-docker` does not exist. Measured with the daemon stopped: the hook starts
it in 1.4 s and the daemon survives the hook's exit.

`AGENTS.md`, "Environment cache": rewritten. A pom change needs nothing; the setup script is changed only when something
it installs changes. The checklist item about the cache key is removed. The `# Cache key` label stays in the script as a
way to force a rebuild; its value no longer tracks the poms.

Not done: Ryuk (`testcontainers/ryuk`) is not in the pre-pulled list. It is 2 MB and the test pulls it on first use
(1.6 s measured), so it is not worth a setup script change.
<!-- SECTION:NOTES:END -->
