package be.appify.prefab.avro.format;

import be.appify.prefab.core.format.FormatConfiguration;
import be.appify.prefab.core.format.SerializationFormatProvider;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import java.util.List;
import java.util.ServiceLoader;
import org.apache.avro.Schema;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.convert.support.DefaultConversionService;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class AvroFormatConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(FormatConfiguration.class, AvroFormatConfiguration.class))
            .withBean(JsonMapper.class, () -> JsonMapper.builder().build());

    @Test
    void registersAndCustomizesAvroWhenPrefabIsEnabled() {
        var schema = Schema.createRecord("Event", null, "example", false, List.of());
        runner.withBean(PrefabCoreConfiguration.class, () -> mock(PrefabCoreConfiguration.class))
                .withBean(AvroFormatCustomizer.class, () -> format -> format.registerReaderSchema(String.class, schema))
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(AvroFormat.class);
                    var avro = context.getBean(AvroFormat.class);
                    assertThat(avro.readerSchemaFor(String.class)).contains(schema);
                    assertThat(context.getBean(SerializationFormats.class).get(AvroFormat.class)).isSameAs(avro);
                });
    }

    @Test
    void doesNotRegisterAvroWhenPrefabIsDisabled() {
        runner.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(AvroFormat.class));
    }

    @Test
    void discoversTheAvroProviderOutsideSpring() {
        var format = ServiceLoader.load(SerializationFormatProvider.class).stream()
                .map(ServiceLoader.Provider::get)
                .map(provider -> provider.create(new DefaultConversionService(), new EventRegistry()))
                .filter(AvroFormat.class::isInstance)
                .findFirst();

        assertThat(format).isPresent();
    }
}
