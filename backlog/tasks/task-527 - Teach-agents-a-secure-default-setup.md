---
id: TASK-527
title: Teach agents a secure default setup
status: To Do
assignee: []
created_date: '2026-12-09 12:00'
labels:
  - security
  - documentation
  - agent-guidance
milestone: m-14
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
AI agents build applications with Prefab by copying the cheat sheet, recipes and examples. Security guidance is
currently scattered (feature guide §7.19, cheat sheet rows) and never stated as one secure baseline. Agents also
weaken security to make a test pass, for example with `@Security(enabled = false)`, a permit-all customizer or
local authentication settings in production.

Add one security recipe that states the baseline (`prefab-security`, strict mode, JWT audience, explicit public
endpoints, the report of TASK-518) and the fixes for failures agents hit. Add cheat-sheet entries and a benchmark
task that checks an agent keeps the application secure during an ordinary feature change. This is app-developer
guidance, so it must not reference contributor conventions.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 `backlog/docs/recipes/` has a security recipe linked from the index, within the recipe budget, backed by a build-verified example
- [ ] #2 The cheat sheet states the baseline and never shows an insecure shortcut without a production warning
- [ ] #3 A benchmark task gives a feature change whose test fails until the agent adds the right `@Security` rule, and fails the run if the agent disables security or permits all requests
- [ ] #4 `RecipeDocumentationTest`, `WorkspaceFactoryTest` and `AgentGuidanceBundleTest` pass; the `maven-plugin/pom.xml` example includes and `benchmark/contexts/recipes/` are aligned
- [ ] #5 Updated as TASK-516, TASK-517 and TASK-518 land, so 1.1 ships consistent guidance
<!-- AC:END -->
