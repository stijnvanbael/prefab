---
id: m-9
title: "Thymeleaf frontend"
---

## Description

A server-rendered Thymeleaf frontend generated from Prefab metadata: list, detail, create/update forms, actions and
navigation for every aggregate and `@ViewOf` view, so a back-office or line-of-business UI exists as soon as the domain
model compiles.

Two non-negotiable qualities:

- **Fully themable**: all styling flows from documented design tokens; a theme can be swapped by configuration or by
  adding a theme artifact, including dark mode, without touching templates.
- **Every view fully customizable**: any generated page, fragment or field widget can be overridden by the
  application, from changing one field's widget up to replacing a whole page, without forking the generator and
  without losing the generated parts that were not overridden.

Builds on the frontend extension contract of the "Custom frontends" milestone (TASK-411). Security, tenant scoping,
validation and paging come from the generated services, never re-implemented in templates.

Ships **incubating** in 1.0 (decision-020): the Thymeleaf frontend may change in any minor release, with a changelog
entry. Its remaining tasks are not 1.0 work.

The work to make it final (API tiering, template contract, showcase and screen tests, remaining form gaps, graduation)
is planned in milestone m-14 "Prefab 1.1"; TASK-422 moved there. TASK-435 (polymorphic aggregates) stays here.
