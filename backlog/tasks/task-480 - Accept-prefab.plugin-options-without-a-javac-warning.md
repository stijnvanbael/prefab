---
id: TASK-480
title: Accept prefab.plugin options without a javac warning
status: To Do
assignee: []
created_date: '2026-12-05 18:00'
updated_date: '2026-12-07 12:00'
labels:
  - configuration
milestone: m-14
dependencies: []
priority: low
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Found while implementing TASK-476.

`PrefabProcessor.getSupportedOptions()` lists the fixed options and the `prefab.frontend.<id>.default` option of each
built-in frontend, but no `prefab.plugin.<id>.enabled` option. `PrefabConfiguration` reads these options anyway, so
they work, but javac reports every `-A` option that no processor claims ("The following options were not recognized
by any processor"). An application that turns a plugin off with `-Aprefab.plugin.handwrittencode.enabled=false`
therefore gets a warning, which fails builds that use `-Werror`.

The ids are aliases of plugin classes (fully qualified name, simple name, shortened name, package segment), and the
comment in `getSupportedOptions()` explains why plugins are not loaded there. Find a way to claim the options of the
built-in plugins (a fixed list, like the frontends, kept in line by a test), or document that the warning is expected.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Disabling a built-in plugin with `-Aprefab.plugin.<id>.enabled=false` compiles without an unrecognized-option warning, or the configuration reference says why the warning appears
- [ ] #2 A test covers the chosen behaviour
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
