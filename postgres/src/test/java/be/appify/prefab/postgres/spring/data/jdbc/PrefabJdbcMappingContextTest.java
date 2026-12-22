package be.appify.prefab.postgres.spring.data.jdbc;

import be.appify.prefab.core.annotations.DbDocument;
import be.appify.prefab.core.annotations.Transient;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;

class PrefabJdbcMappingContextTest {

    @Test
    void transientFieldsAreExcludedFromPersistentProperties() {
        var context = new PrefabJdbcMappingContext(new PrefabNamingStrategy());
        var entity = context.getRequiredPersistentEntity(Product.class);
        var propertyNames = new ArrayList<String>();

        entity.doWithProperties((org.springframework.data.mapping.PropertyHandler<org.springframework.data.relational.core.mapping.RelationalPersistentProperty>) property ->
                propertyNames.add(property.getName()));

        assertThat(propertyNames)
                .contains("id", "name")
                .doesNotContain("previewToken");
        assertThat(entity.getPersistentProperty("previewToken")).isNull();
    }

    @Test
    void onlyDocumentListsCarryDeclaredTypesWithoutChangingTheAggregate() {
        var context = new PrefabJdbcMappingContext(new PrefabNamingStrategy());
        var entity = context.getRequiredPersistentEntity(Lists.class);
        var values = new ArrayList<>(List.of("first", "second"));
        var aggregate = new Lists(values, values);
        var accessor = entity.getPropertyAccessor(aggregate);
        var documentProperty = entity.getRequiredPersistentProperty("document");

        var document = (JsonbList<?>) requireNonNull(accessor.getProperty(documentProperty));

        assertThat(document).isEqualTo(values);
        assertThat(document.declaredType()).isEqualTo(documentProperty.getTypeInformation());
        assertThat(accessor.getProperty(entity.getRequiredPersistentProperty("ordinary"))).isSameAs(values);
        assertThat(accessor.getBean()).isSameAs(aggregate);
        assertThat(aggregate.document()).isSameAs(values);
        assertThat(document.removeFirst()).isEqualTo("first");
        assertThat(values).containsExactly("second");
    }

    record Lists(@DbDocument List<String> document, List<String> ordinary) {
    }

    record Product(
            String id,
            String name,
            @Transient String previewToken
    ) {
    }
}
