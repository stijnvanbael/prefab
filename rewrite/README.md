# prefab-rewrite

OpenRewrite recipes that upgrade an application from the previous minor version of Prefab to the version of this
artifact. Applications use them through the OpenRewrite Maven plugin; see
[Upgrading Prefab](../backlog/docs/upgrading.md). This module is never a dependency of an application.

## Layout

| Path | Purpose |
|---|---|
| `src/main/resources/META-INF/rewrite/prefab.yml` | The entry point `be.appify.prefab.rewrite.UpgradePrefab`; Maven filters `@project.version@` into it, so each release names its own target version |
| `src/main/java/be/appify/prefab/rewrite/` | One recipe per mechanical change |
| `src/test/java/be/appify/prefab/rewrite/` | One before/after `RewriteTest` per recipe; the previous release's API is stubbed with `dependsOn` so the tests keep compiling after the deprecated API is removed from `prefab-core` |
| `verify-showcase-upgrade.sh` | Upgrades the showcase as the previous release shipped it and compiles it against this build |

## Adding a recipe for a breaking change or deprecation

1. Write the recipe (a declarative recipe in `prefab.yml` when OpenRewrite already has the building block, otherwise a
   Java recipe) and list it in `UpgradePrefab`.
2. Add a before/after test, including a case that must stay unchanged.
3. Add the entry to `CHANGELOG.md` under **Breaking Changes** or **Deprecations**, ending with
   ``Recipe: `be.appify.prefab.rewrite.<Name>` ``. If the change cannot be automated, end it with
   `Not automated: <reason>` instead. `release.sh` refuses a release without one of the two.
4. List the recipe, or the reason there is none, in `backlog/docs/upgrading.md`.
5. When a recipe replaces a type with another, check that the new type exists in `prefab-core`
   (`UpgradePrefabRecipeTest` does this for the event formats).

A recipe only lives for one minor version: delete it when the release after the one it targets is out, and keep the
deprecated API in `prefab-core` for at least one minor-version cycle first (see the versioning policy in the
changelog).

## Running the checks

```bash
mvn -pl rewrite -am test
rewrite/verify-showcase-upgrade.sh
```
