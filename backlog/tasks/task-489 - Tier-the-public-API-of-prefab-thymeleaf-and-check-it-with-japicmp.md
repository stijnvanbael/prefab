---
id: TASK-489
title: Tier the public API of prefab-thymeleaf and check it with japicmp
status: To Do
assignee: []
created_date: '2026-12-07 12:00'
labels:
  - thymeleaf
  - api
milestone: m-14
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
`be.appify.prefab.thymeleaf` is one package of 60 public types (about 5,300 lines) that `package-info.java` marks
`@Incubating` as a whole, and `prefab-thymeleaf` has no `japicmp-maven-plugin` configuration. Graduating the module as it
is (TASK-493) would turn all 60 types into API under the full compatibility policy, including types no application
should touch. The incubating tier still allows breaking changes in a minor release, so 1.1 is the last cheap moment to
shrink the surface.

## Analysis

The generated `{Name}ScreenController` and its companions reference about 33 runtime types: the screen model
(`ListScreen`, `DetailScreen`, `ConfirmScreen`, `ScreenRow`, `ScreenColumn`, `ScreenField`, `ScreenFilter`,
`ScreenLink`, `ScreenAction`, `ScreenBinary`, `ScreenQuery`, `FilterWidget`), the forms (`Forms`, `FormDefinition`,
`FormExchange`, `FormOption`, `FormOutcome`, `FormValues`), `Screens`, `ScreenViews`, `PrefabScreens`,
`ChildSection(s)`, `NavigationEntry`, `ScreenRoute` and `ScreenTemplateManifest`. These are generated-code support.

The interfaces an application implements or calls are API candidates: `NavigationContributor`,
`ReferenceChoiceProvider`, `ChildSectionProvider`, `ScreenRouteProvider`, `ScreenTemplateProvider`,
`ScreenAuthorization`, plus `ScreenMessages` (translation coverage), `PrefabThymeleafProperties` and `TemplateEjector`
(or its replacement, TASK-491). Several of these are implemented by generated code too; mark each `@Implementable` or
`@CallOnly`.

Everything else (auto-configurations, the shell dialect, the exception handler, theme resource handling, template
resolution, `FormBinder`, `FormBuilder`, ...) moves to `be.appify.prefab.thymeleaf.internal`. The processor plugin
package `be.appify.prefab.processor.thymeleaf` is processor-internal already; confirm the architecture test treats it so.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Every public type of `prefab-thymeleaf` is marked API, generated-code support or internal per type or package; none stays incubating by package default
- [ ] #2 Internal types live in `...thymeleaf.internal` and the tier architecture test passes
- [ ] #3 `prefab-thymeleaf` has a japicmp configuration like the other runtime modules, ready to use 1.1.0 as its baseline
- [ ] #4 Each moved or removed type has a changelog entry under the incubating rules, with a `Recipe:` (preferred, `prefab-rewrite`) or `Not automated:` reason
- [ ] #5 The extension-point guide (compatibility tiers), recipes and cheat sheet name only API types for application code
<!-- AC:END -->

## Definition of Done
<!-- DOD:BEGIN -->
- [ ] #1 All acceptance criteria are tested
- [ ] #2 The build is green
- [ ] #3 Code is clean (refactored)
<!-- DOD:END -->
