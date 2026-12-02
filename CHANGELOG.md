# Changelog

All notable Prefab changes are recorded here. Entries are grouped by release and distinguish breaking changes,
new features, and bug fixes. Use `- None.` when a category has no changes so each release states that explicitly.

## Versioning policy

Prefab follows [Semantic Versioning 2.0.0](https://semver.org/):

- **MAJOR** versions may remove or change public annotations, generated artefacts, extension points, or behavior
  incompatibly. Deprecate the old contract in a minor release and retain it for at least one minor-version cycle
  before removing or changing it in a major release. Document the deprecation and migration path.
- **MINOR** versions add backwards-compatible public capabilities and may deprecate existing contracts.
- **PATCH** versions contain backwards-compatible bug fixes and internal changes.

## [Unreleased]

### Breaking Changes

- Remove the unused `prefab-terraform` artifact and compile-time GCP generator. This owner-approved removal needs no migration or deprecation; no replacement provider is included.
- Avro runtime support is now optional and lives in `prefab-avro`; applications using `AvroFormat` must add
  `prefab-avro` as a compile and runtime dependency and keep `prefab-avro-processor` on the annotation-processor path.
  The `AvroFormat` class name and package are unchanged.

### New Features

- Add generated Thymeleaf screens, theme metadata, localization, and theme overrides.
- Add opt-in Micrometer observations and propagate message lineage across application boundaries.
- Add custom serialization formats for Prefab Streams state and in-process wall-clock punctuation.
- Add `prefab-maven-plugin` with the `install-agent-guidance` goal, which installs the cheat sheet, task recipes and reference docs of the Prefab version in use into an application project for Claude Code and `AGENTS.md`-based agents without overwriting project-specific instructions.

### Bug Fixes

- Fix audit timestamp handling and isolate SNS/SQS subscriptions between tests.
- Share Testcontainers instances between contexts when container reuse is disabled.
