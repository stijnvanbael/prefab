# Upgrade Prefab to a new version

**Budget:** 750 tokens. **Verified example:** [Event serialization migration](../../../rewrite/src/test/java/be/appify/prefab/rewrite/MigrateEventSerializationTest.java), the before/after test of one recipe step.

Run the OpenRewrite recipe before reading the changelog or editing code. It raises the Prefab version and rewrites deprecated code deterministically; what it leaves is small.

```bash
mvn org.openrewrite.maven:rewrite-maven-plugin:run -Drewrite.recipeArtifactCoordinates=be.appify.prefab:prefab-rewrite:RELEASE_VERSION -Drewrite.activeRecipes=be.appify.prefab.rewrite.UpgradePrefab
```

**Rules**
- Replace `RELEASE_VERSION` with the target release. Upgrade one minor version at a time, running each release's recipe in order.
- Commit or stash first, then review `git diff`; the recipe changes `pom.xml` and source files in place.
- Run it while `pom.xml` still names the previous version. Never raise the version yourself first: the plugin compiles the application before the recipe runs, so the old imports fail (`package be.appify.prefab.core.kafka does not exist`). If you did, restore `pom.xml` and run it again.
- Use the same version for every `be.appify.prefab` dependency and the annotation processor; the recipe sets all of them.
- Then run `mvn verify`. Fix what is left with the changelog entries marked `Not automated:` and with the compiler's deprecation messages.
- Run the recipe again: an upgraded application must stay unchanged.

**Test:** `mvn verify` passes without Prefab deprecation warnings.

**Common mistake:** editing code from the changelog before running the recipe, which duplicates its work and hides its diff.

Details: [Upgrading Prefab](../upgrading.md).
