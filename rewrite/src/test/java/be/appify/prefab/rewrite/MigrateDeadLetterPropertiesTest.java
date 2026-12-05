package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.config.Environment;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.properties.Assertions.properties;
import static org.openrewrite.yaml.Assertions.yaml;

class MigrateDeadLetterPropertiesTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(Environment.builder().scanYamlResources().build()
                .activateRecipes("be.appify.prefab.rewrite.MigrateDeadLetterProperties"));
    }

    @Test
    void renamesTheAliasesInApplicationProperties() {
        rewriteRun(properties("""
                prefab.dlt.name=orders.dlt
                prefab.dlt.retries.limit=3
                prefab.dlt.retries.initial-interval-ms=500
                prefab.dlt.retries.max-interval-ms=10000
                prefab.dlt.retries.multiplier=2.0
                """, """
                prefab.dlt.topic.name=orders.dlt
                prefab.dlt.retries.limit=3
                prefab.dlt.retries.minimum-backoff-ms=500
                prefab.dlt.retries.maximum-backoff-ms=10000
                prefab.dlt.retries.backoff-multiplier=2.0
                """, spec -> spec.path("src/main/resources/application.properties")));
    }

    @Test
    void renamesTheAliasesInApplicationYaml() {
        rewriteRun(yaml("""
                prefab:
                  dlt:
                    name: orders.dlt
                    retries:
                      limit: 3
                      initial-interval-ms: 500
                      max-interval-ms: 10000
                      multiplier: 2.0
                """, """
                prefab:
                  dlt:
                    topic.name: orders.dlt
                    retries:
                      limit: 3
                      minimum-backoff-ms: 500
                      maximum-backoff-ms: 10000
                      backoff-multiplier: 2.0
                """, spec -> spec.path("src/main/resources/application.yml")));
    }

    @Test
    void leavesTheDocumentedNamesUnchanged() {
        rewriteRun(properties("""
                prefab.dlt.topic.name=orders.dlt
                prefab.dlt.retries.minimum-backoff-ms=500
                prefab.dlt.retries.maximum-backoff-ms=10000
                prefab.dlt.retries.backoff-multiplier=2.0
                prefab.dlt.non-retryable-exceptions=com.example.Fatal
                """, spec -> spec.path("src/main/resources/application.properties")));
    }
}
