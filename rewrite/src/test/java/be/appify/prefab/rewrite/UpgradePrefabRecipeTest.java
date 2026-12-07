package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.config.Environment;
import org.openrewrite.Recipe;

import static org.assertj.core.api.Assertions.assertThat;

class UpgradePrefabRecipeTest {
    /** Stable name: applications put it in scripts and CI (compatibility policy, "Build tooling and configuration"). */
    private static final String RECIPE = "be.appify.prefab.rewrite.UpgradePrefab";

    @Test
    void publishesTheUpgradeRecipeForThisRelease() {
        var recipe = load();

        assertThat(recipe.getDisplayName()).endsWith(System.getProperty("prefab.version"));
        assertThat(recipe.getRecipeList()).extracting(Recipe::getName)
                .containsExactly(
                        UpgradePrefabDependencies.class.getName(),
                        MigrateEventSerialization.class.getName(),
                        MigrateSseRegistry.class.getName(),
                        MigrateOperationAnnotations.class.getName(),
                        MigrateCreateOrUpdate.class.getName(),
                        MigrateRequestGroups.class.getName(),
                        MigrateServiceKeys.class.getName(),
                        "be.appify.prefab.rewrite.RenamePage",
                        "be.appify.prefab.rewrite.MigrateStreamBackend",
                        "be.appify.prefab.rewrite.MoveEventRegistry",
                        "be.appify.prefab.rewrite.MoveMessagingRuntimePackages",
                        "be.appify.prefab.rewrite.MigrateDeadLetterProperties",
                        "be.appify.prefab.rewrite.MigrateBinaryContent",
                        MigrateEventPublishing.class.getName(),
                        "be.appify.prefab.rewrite.MigrateDomainEventDispatcher");
    }

    @Test
    void upgradesDependenciesToTheVersionOfThisRelease() {
        var upgrade = (UpgradePrefabDependencies) load().getRecipeList().getFirst();

        assertThat(upgrade.getVersion()).isEqualTo(System.getProperty("prefab.version"));
    }

    @Test
    void migratesToClassesThatExistInThisRelease() throws ClassNotFoundException {
        Class.forName("be.appify.prefab.core.format.JsonFormat");
        Class.forName("be.appify.prefab.avro.format.AvroFormat");
        Class.forName("be.appify.prefab.core.spring.PrefabPage");
        Class.forName("be.appify.prefab.core.messaging.EventRegistry");
        Class.forName("be.appify.prefab.core.messaging.EventRegistryCustomizer");
    }

    private static Recipe load() {
        return Environment.builder().scanYamlResources().build().activateRecipes(RECIPE);
    }
}
