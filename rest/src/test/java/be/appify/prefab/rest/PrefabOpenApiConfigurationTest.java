package be.appify.prefab.rest;

import be.appify.prefab.core.annotations.Doc;
import be.appify.prefab.core.annotations.Example;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.media.Schema;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springdoc.core.converters.PropertyCustomizingConverter;

import static org.assertj.core.api.Assertions.assertThat;

class PrefabOpenApiConfigurationTest {
    record Request(@Doc("Document title") @Example("Sample") String title,
                   @Doc("Fallback") @Example("fallback")
                   @io.swagger.v3.oas.annotations.media.Schema(description = "Explicit", example = "explicit")
                   String other,
                   @Example("42") int quantity,
                   @io.swagger.v3.oas.annotations.media.Schema(example = "42") int expectedQuantity,
                   @Doc("Nested value") Nested nested,
                   @io.swagger.v3.oas.annotations.media.Schema(description = "Nested value") Nested expectedNested) {
    }

    record Nested(String value) {
    }

    @Test
    void appliesAnnotationsToResolvedSchemaProperties() {
        var converters = new ModelConverters();
        converters.addConverter(new PropertyCustomizingConverter(
                Optional.of(List.of(new PrefabOpenApiConfiguration().prefabPropertyCustomizer()))));

        var schema = converters.readAll(Request.class).get("Request");
        assertThat(schema).isNotNull();
        var title = (Schema<?>) schema.getProperties().get("title");
        assertThat(title.getDescription()).isEqualTo("Document title");
        assertThat(title.getExample()).isEqualTo("Sample");
        var other = (Schema<?>) schema.getProperties().get("other");
        assertThat(other.getDescription()).isEqualTo("Explicit");
        assertThat(other.getExample()).isEqualTo("explicit");
        var quantity = (Schema<?>) schema.getProperties().get("quantity");
        var expectedQuantity = (Schema<?>) schema.getProperties().get("expectedQuantity");
        assertThat(quantity.getExample()).isEqualTo(expectedQuantity.getExample());
        var nested = (Schema<?>) schema.getProperties().get("nested");
        var expectedNested = (Schema<?>) schema.getProperties().get("expectedNested");
        assertThat(nested.getDescription()).isEqualTo(expectedNested.getDescription());
        assertThat(nested.get$ref()).isEqualTo(expectedNested.get$ref());
    }
}
