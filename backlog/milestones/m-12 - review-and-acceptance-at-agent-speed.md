---
id: m-12
title: "Review and acceptance at agent speed"
---

## Description

Prefab speeds up writing an application several times over, and coding agents on top of Prefab speed it up again.
The bottleneck has moved to the people who check the result: **code review** and **user acceptance testing (UAT)**
cannot keep up with the volume of changes an application team now produces.

Prefab is in a good position to help, because an application's behaviour is described by a compact, declarative
model, and the code generated from it is deterministic and covered by Prefab's own tests. Reviewers should be able to
judge a change by its effect on the model and by evidence of its behaviour, and read code closely only where the risk
calls for it.

Solutions are **not decided yet** (owner, 2026-12-02). The first step is an analysis that compares the candidate
directions below, picks the ones to build, and records the choice as an ADR before implementation tasks are created.

## Target outcomes

- A reviewer can see what a change does to an application's behaviour (operations, endpoints, access rules, stored
  data, events, contracts) without reading generated code.
- Each change can be classified by risk, so low-risk changes need little or no human review and people spend their
  time on business rules, security, tenancy and breaking changes.
- The concerns that make reviewers read code line by line (authorization, tenant isolation, breaking contracts,
  untested business logic) are backed by generated, verifiable evidence.
- UAT takes minutes instead of an open-ended session: stakeholders get a running build of the change with realistic
  data, a clear list of what to check, and evidence of the scenarios already exercised.
- Teams can measure where review and acceptance time goes, so they can see whether these capabilities help.

## Candidate directions (to evaluate)

Shrink what a person has to read:

- A deterministic model snapshot and a plain-language change report per pull request, derived from the same metadata
  as `target/prefab/agent-context.md`.
- Risk tiers per change (generated code, annotation changes, hand-written logic, security/tenancy/destructive
  migrations), usable for labels or review routing.
- One "additive or breaking" verdict combining REST contract diffs, event schema compatibility and destructive
  migration detection.
- Moving more business rules from method bodies into declarative constructs, and tracking the hand-written share.

Review intent before code:

- Scenario-first workflow: Given/When/Then scenarios written with the generated test client, object mothers and
  assertions are reviewed before implementation.

Automate UAT:

- A preview build per change on the in-memory backend with generated screens and demo data from object mothers.
- Browser walkthroughs generated from the Thymeleaf `ScreenTemplateManifest`, recorded as video and screenshots.
- A UAT checklist derived from the change report.
- Screenshot comparison of generated screens.

Generate evidence for the scary parts:

- An operation × role authorization matrix, committed, diffed and enforced by a test.
- Generated tenant isolation conformance tests.
- Mutation testing scoped to hand-written code; property-based tests derived from validation annotations.

Process support:

- Auto-merge eligibility per intent, based on benchmark reliability.
- Per-operation feature flags for merge-before-review of low-risk changes.
- A Prefab-aware review checklist for review agents, extending the hand-written code checks.

## Related tasks

- TASK-185 (Mermaid architecture diagram) and TASK-321 (versioned REST endpoint contracts) are possible building blocks.
- TASK-186 (Prefab Playground) shares the hosted in-memory preview with the UAT direction.
- TASK-389 (benchmark baselines) supplies the reliability data the auto-merge direction would rely on.

These tasks keep their current milestones until the analysis decides they belong here.

## Out of scope

Replacing human judgement on business rules, and review tooling unrelated to Prefab's model. Pure process advice for
application teams belongs in app-developer guidance (recipes, cheat sheet), not in framework features.
