---
id: m-13
title: "Stakeholder feedback loop"
---

## Description

Now that building is cheap, the slowest part of delivering an application is finding out what stakeholders actually
want: questions wait for meetings, feedback arrives vague and late, and misunderstandings surface only after a
feature is built.

Prefab can shorten this loop. Changing the model is cheap, the generated screens make every change visible right away,
and the model knows its own structure well enough to say which behaviour is still unspecified. The goal is to show
working software instead of asking open questions, ask narrow questions instead of broad ones, and capture feedback
in a structured form an agent can act on.

Solutions are **not decided yet** (owner, 2026-12-02). The first step is an analysis that compares the candidate
directions below, picks the ones to build, and records the choice as an ADR before implementation tasks are created.

## Target outcomes

- Stakeholders react to running software with realistic data, within the same day or the same workshop, instead of to
  documents or mock-ups.
- Feedback is anchored to the model element it concerns (aggregate, field, operation, screen) and flows into the
  backlog or an agent prompt without being retyped.
- Unspecified behaviour is found from the model before it is built, and turned into narrow questions stakeholders can
  answer asynchronously.
- Stakeholders can read and verify the model in their own language.
- Approved feedback becomes executable acceptance scenarios, so it is never lost.
- Real usage data can settle questions that opinions cannot.

## Candidate directions (to evaluate)

Show instead of asking:

- A fast reload loop for model changes on the in-memory backend and generated screens, usable in a live modelling
  workshop (event storming, domain storytelling).
- Cheap alternative versions of a model, shown side by side for stakeholders to choose between.

Collect feedback where it happens:

- A feedback widget on generated preview screens that records the aggregate, field and operation behind each
  comment, using the Thymeleaf `ScreenTemplateManifest`.
- Turning recorded stakeholder sessions into proposed requirements, model changes and open questions.
- Converting approved feedback into Given/When/Then scenarios with the generated test client.

Speak the stakeholders' language:

- A plain-language narrative of the model ("An admin can cancel an Order, giving a reason") and a generated glossary
  built from `@Doc`.

Let the model tell you what to ask:

- Generated open questions about unspecified behaviour (references on delete, optional versus default values, missing
  state transitions, access per role), sent as multiple-choice questions with a proposed default and a deadline; the
  decision is logged.

Learn from real use:

- Generated usage metrics per operation, filter and screen.
- Per-operation feature flags for early release to a small group of users.

## Related tasks

- TASK-431 (describe operations with `@Doc`) and TASK-185 (Mermaid architecture diagram) are possible building blocks
  for the plain-language view.
- TASK-186 (Prefab Playground) and the "Review and acceptance at agent speed" milestone (m-12) share the preview build.

These tasks keep their current milestones until the analysis decides they belong here.

## Out of scope

Replacing stakeholder decisions with AI-generated answers, and general-purpose survey or product-analytics tooling
unrelated to Prefab's model. Pure process advice for application teams (demo cadence, decision owners, feedback
deadlines) belongs in app-developer guidance, not in framework features.
