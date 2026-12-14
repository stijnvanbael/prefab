package be.appify.prefab.core.diagnostics;

import be.appify.prefab.core.logging.LogCapture;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

class UnknownPropertiesCheckTest {
    private static final PrefabPropertyMetadata METADATA = PrefabPropertyMetadata.load(
            UnknownPropertiesCheckTest.class.getClassLoader());

    @ParameterizedTest
    @ValueSource(strings = {
            "prefab.dlt.retries.limit",
            "prefab.dlt.retries.minimumBackoffMs",
            "prefab.rate-limit.refill-period",
            "prefab.fixture.names[0]",
            "prefab.fixture.labels.any-key",
            "spring.application.name",
            "prefabulous.thing"})
    void recognisesKnownAndForeignProperties(String key) {
        var check = checkFor(Map.of(key, "x"));

        assertThat(check.findings()).isEmpty();
    }

    @Test
    void suggestsTheClosestKnownPropertyForATypo() {
        var check = checkFor(Map.of("prefab.dlt.retries.limitt", "3"));

        assertThat(check.findings()).containsExactly(
                "  prefab.dlt.retries.limitt (did you mean prefab.dlt.retries.limit?)");
    }

    @Test
    void namesTheReplacementOfARenamedProperty() {
        var check = checkFor(Map.of("prefab.dlt.retries.initial-interval-ms", "10"));

        assertThat(check.findings()).containsExactly(
                "  prefab.dlt.retries.initial-interval-ms (renamed: use prefab.dlt.retries.minimum-backoff-ms)");
    }

    @Test
    void listsAPropertyWithoutSuggestionWhenNothingIsClose() {
        var check = checkFor(Map.of("prefab.something.completely.different.from.anything", "x"));

        assertThat(check.findings()).containsExactly("  prefab.something.completely.different.from.anything");
    }

    @Test
    void doesNotAcceptKeysBelowAPlainProperty() {
        var check = checkFor(Map.of("prefab.dlt.retries.limit.extra", "3"));

        assertThat(check.findings()).hasSize(1);
    }

    @Test
    void ignoresEnvironmentVariables() {
        var environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(
                new SystemEnvironmentPropertySource("env", Map.of("PREFAB_DLT_RETRIES_LIMITT", "3")));

        assertThat(new UnknownPropertiesCheck(environment, METADATA).findings()).isEmpty();
    }

    @Test
    void logsOneWarningThatListsEveryUnknownProperty() {
        var check = checkFor(Map.of("prefab.dlt.retries.limitt", "3", "prefab.lineage.enabeld", "true"));

        try (var log = LogCapture.of(UnknownPropertiesCheck.class)) {
            check.afterSingletonsInstantiated();

            assertThat(log.messages()).singleElement().satisfies(message -> assertThat(message)
                    .contains("These prefab.* properties are not read by any Prefab module")
                    .contains("prefab.dlt.retries.limitt (did you mean prefab.dlt.retries.limit?)")
                    .contains("prefab.lineage.enabeld (did you mean prefab.lineage.enabled?)")
                    .contains("prefab.configuration.warn-unknown=false"));
        }
    }

    @Test
    void staysQuietWhenEverythingIsKnown() {
        var check = checkFor(Map.of("prefab.dlt.retries.limit", "3"));

        try (var log = LogCapture.of(UnknownPropertiesCheck.class)) {
            check.afterSingletonsInstantiated();

            assertThat(log.messages()).isEmpty();
        }
    }

    @Test
    void canBeSwitchedOff() {
        var check = checkFor(Map.of("prefab.dlt.retries.limitt", "3", UnknownPropertiesCheck.ENABLED, "false"));

        try (var log = LogCapture.of(UnknownPropertiesCheck.class)) {
            check.afterSingletonsInstantiated();

            assertThat(log.messages()).isEmpty();
        }
    }

    @Test
    void warnsWhenTheApplicationContextStarts() {
        var runner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(UnknownPropertiesConfiguration.class))
                .withPropertyValues("prefab.dlt.retries.limitt=3");

        try (var log = LogCapture.of(UnknownPropertiesCheck.class)) {
            runner.run(context -> assertThat(context).hasNotFailed());

            assertThat(log.messages()).singleElement().asString()
                    .contains("prefab.dlt.retries.limitt (did you mean prefab.dlt.retries.limit?)");
        }
    }

    private static UnknownPropertiesCheck checkFor(Map<String, Object> properties) {
        var environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test", properties));
        return new UnknownPropertiesCheck(environment, METADATA);
    }
}
