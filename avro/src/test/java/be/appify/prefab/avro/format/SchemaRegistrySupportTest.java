package be.appify.prefab.avro.format;

import be.appify.prefab.core.diagnostics.PrefabConfigurationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;

import static be.appify.prefab.avro.format.SchemaRegistrySupport.MOCK_SCHEMA_REGISTRY_ENABLED;
import static be.appify.prefab.avro.format.SchemaRegistrySupport.MOCK_SCHEMA_REGISTRY_URL;
import static be.appify.prefab.avro.format.SchemaRegistrySupport.SCHEMA_REGISTRY_URL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SchemaRegistrySupportTest {

    @ParameterizedTest
    @ValueSource(strings = {"https://registry.example:8081", "mock://application-testdriver"})
    void preservesExplicitUrlsAndUnrelatedSettingsOutsideMockMode(String url) {
        var settings = Map.of(
                SCHEMA_REGISTRY_URL, url, "auto.register.schemas", false,
                "value.subject.name.strategy", "io.confluent.kafka.serializers.subject.RecordNameStrategy");

        assertThat(SchemaRegistrySupport.resolve(settings)).containsExactlyInAnyOrderEntriesOf(settings);
    }

    @Test
    void scopedSettingsOverrideCommonSettingsOutsideMockMode() {
        var common = Map.of(SCHEMA_REGISTRY_URL, "https://common.example", "auto.register.schemas", true);
        var streams = Map.of(
                SCHEMA_REGISTRY_URL, "https://streams.example", "auto.register.schemas", false,
                "normalize.schemas", true);

        assertThat(SchemaRegistrySupport.resolve(common, streams))
                .containsEntry(SCHEMA_REGISTRY_URL, "https://streams.example")
                .containsEntry("auto.register.schemas", false)
                .containsEntry("normalize.schemas", true);
    }

    @Test
    void inheritsCommonUrlWhenStreamsDoesNotSupplyOne() {
        assertThat(SchemaRegistrySupport.resolve(
                Map.of(SCHEMA_REGISTRY_URL, "https://common.example"),
                Map.of("auto.register.schemas", false)))
                .containsEntry(SCHEMA_REGISTRY_URL, "https://common.example")
                .containsEntry("auto.register.schemas", false);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://registry.example", "mock://mocked", ""})
    void mockModeOverridesEveryConfiguredUrl(String url) {
        assertThat(SchemaRegistrySupport.resolve(Map.of(
                SCHEMA_REGISTRY_URL, url,
                MOCK_SCHEMA_REGISTRY_ENABLED, "TrUe", "normalize.schemas", true)))
                .containsEntry(SCHEMA_REGISTRY_URL, MOCK_SCHEMA_REGISTRY_URL)
                .containsEntry("normalize.schemas", true);
    }

    @Test
    void commonMockModeCannotBeDisabledByStreamsSettings() {
        assertThat(SchemaRegistrySupport.resolve(
                Map.of(MOCK_SCHEMA_REGISTRY_ENABLED, true, SCHEMA_REGISTRY_URL, "mock://mocked"),
                Map.of(MOCK_SCHEMA_REGISTRY_ENABLED, false, SCHEMA_REGISTRY_URL, "https://streams.example")))
                .containsEntry(SCHEMA_REGISTRY_URL, MOCK_SCHEMA_REGISTRY_URL)
                .containsEntry(MOCK_SCHEMA_REGISTRY_ENABLED, true);
    }

    @Test
    void streamsCanOptIntoMockMode() {
        assertThat(SchemaRegistrySupport.resolve(
                Map.of(MOCK_SCHEMA_REGISTRY_ENABLED, false, SCHEMA_REGISTRY_URL, "https://common.example"),
                Map.of(MOCK_SCHEMA_REGISTRY_ENABLED, "true", SCHEMA_REGISTRY_URL, "https://streams.example")))
                .containsEntry(SCHEMA_REGISTRY_URL, MOCK_SCHEMA_REGISTRY_URL);
    }

    @Test
    void mockModeSuppliesMissingConfiguration() {
        assertThat(SchemaRegistrySupport.resolve(Map.of(MOCK_SCHEMA_REGISTRY_ENABLED, true)))
                .containsEntry(SCHEMA_REGISTRY_URL, MOCK_SCHEMA_REGISTRY_URL);
    }

    @Test
    void resolvesIntoAnIndependentMutableCopy() {
        var common = new HashMap<String, Object>(Map.of(
                MOCK_SCHEMA_REGISTRY_ENABLED, true,
                SCHEMA_REGISTRY_URL, "https://common.example"));
        var streams = new HashMap<String, Object>(Map.of(SCHEMA_REGISTRY_URL, "mock://mocked"));
        var originalCommon = Map.copyOf(common);
        var originalStreams = Map.copyOf(streams);

        var resolved = SchemaRegistrySupport.resolve(common, streams);
        resolved.put("auto.register.schemas", false);

        assertThat(common).containsExactlyInAnyOrderEntriesOf(originalCommon);
        assertThat(streams).containsExactlyInAnyOrderEntriesOf(originalStreams);
        assertThat(resolved).containsEntry(SCHEMA_REGISTRY_URL, MOCK_SCHEMA_REGISTRY_URL);
    }

    @Test
    void failsClearlyWhenConfigurationIsMissing() {
        assertThatThrownBy(() -> SchemaRegistrySupport.resolve(Map.of()))
                .isInstanceOf(PrefabConfigurationException.class)
                .hasMessageContaining(SCHEMA_REGISTRY_URL)
                .hasMessageContaining(MOCK_SCHEMA_REGISTRY_ENABLED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void rejectsBlankUrlsIncludingScopedOverrides(String url) {
        assertThatThrownBy(() -> SchemaRegistrySupport.resolve(
                Map.of(SCHEMA_REGISTRY_URL, "https://common.example"), Map.of(SCHEMA_REGISTRY_URL, url)))
                .isInstanceOf(PrefabConfigurationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "yes", ""})
    void doesNotTreatOtherFlagValuesAsMockOptIn(String flag) {
        assertThatThrownBy(() -> SchemaRegistrySupport.resolve(Map.of(MOCK_SCHEMA_REGISTRY_ENABLED, flag)))
                .isInstanceOf(PrefabConfigurationException.class);
    }
}
