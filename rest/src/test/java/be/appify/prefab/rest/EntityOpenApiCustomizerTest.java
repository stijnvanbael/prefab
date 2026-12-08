package be.appify.prefab.rest;

import be.appify.prefab.rest.EntityOpenApiMetadata.Kind;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class EntityOpenApiCustomizerTest {

    private static EntityOpenApiMetadata product(List<String> defaultSort) {
        return new EntityOpenApiMetadata("Product", "ProductResponse", Kind.AGGREGATE, Optional.empty(),
                List.of("name"), List.of("name", "unitPrice"), defaultSort, Optional.of("name"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Schema<?>> propertiesOf(OpenAPI openApi) {
        return (Map<String, Schema<?>>) (Map<?, ?>) openApi.getComponents().getSchemas().get("ProductResponse")
                .getProperties();
    }

    private static OpenAPI document() {
        var schema = new Schema<>();
        schema.addProperty("name", new StringSchema());
        schema.addProperty("unitPrice", new StringSchema());
        schema.addProperty("note", new StringSchema().title("Remark"));
        var listing = new Operation().addTagsItem("Product");
        var other = new Operation().addTagsItem("Category");
        return new OpenAPI()
                .paths(new Paths().addPathItem("/products", new PathItem().get(listing).delete(other)))
                .components(new Components().addSchemas("ProductResponse", schema));
    }

    @Test
    void marksTheSchemaOfTheEntity() {
        var openApi = document();

        new EntityOpenApiCustomizer(product(List.of("name,asc"))).customise(openApi);

        var schema = openApi.getComponents().getSchemas().get("ProductResponse");
        assertThat(schema.getExtensions()).containsEntry("x-prefab-aggregate", "Product")
                .containsEntry("x-prefab-kind", "aggregate")
                .containsEntry("x-prefab-default-sort", "name,asc")
                .containsEntry("x-prefab-title-field", "name")
                .doesNotContainKey("x-prefab-view-of");
    }

    @Test
    void marksSearchableAndSortableProperties() {
        var openApi = document();

        new EntityOpenApiCustomizer(product(List.of())).customise(openApi);

        var properties = propertiesOf(openApi);
        assertThat(properties.get("name").getExtensions()).containsEntry("x-prefab-searchable", true)
                .containsEntry("x-prefab-sortable", true);
        assertThat(properties.get("unitPrice").getExtensions()).containsEntry("x-prefab-sortable", true)
                .doesNotContainKey("x-prefab-searchable");
        assertThat(properties.get("note").getExtensions()).isNull();
    }

    @Test
    void labelsPropertiesWithoutOverridingAnExplicitTitle() {
        var openApi = document();

        new EntityOpenApiCustomizer(product(List.of())).customise(openApi);

        var properties = propertiesOf(openApi);
        assertThat(properties.get("unitPrice").getTitle()).isEqualTo("Unit price");
        assertThat(properties.get("note").getTitle()).isEqualTo("Remark");
    }

    @Test
    void publishesSeveralDefaultSortOrdersAsList() {
        var openApi = document();

        new EntityOpenApiCustomizer(product(List.of("name,asc", "unitPrice,desc"))).customise(openApi);

        assertThat(openApi.getComponents().getSchemas().get("ProductResponse").getExtensions())
                .containsEntry("x-prefab-default-sort", List.of("name,asc", "unitPrice,desc"));
    }

    @Test
    void groupsOnlyTheOperationsTaggedWithTheEntity() {
        var openApi = document();

        new EntityOpenApiCustomizer(product(List.of())).customise(openApi);

        var path = openApi.getPaths().get("/products");
        assertThat(path.getGet().getExtensions()).containsEntry("x-prefab-aggregate", "Product");
        assertThat(path.getDelete().getExtensions()).isNull();
    }

    @Test
    void linksAViewToItsAggregate() {
        var openApi = document();
        var view = new EntityOpenApiMetadata("ProductSummary", "ProductResponse", Kind.VIEW, Optional.of("Product"),
                List.of(), List.of(), List.of(), Optional.empty());

        new EntityOpenApiCustomizer(view).customise(openApi);

        assertThat(openApi.getComponents().getSchemas().get("ProductResponse").getExtensions())
                .containsEntry("x-prefab-kind", "view")
                .containsEntry("x-prefab-view-of", "Product");
    }

    @Test
    void leavesADocumentWithoutTheSchemaUntouched() {
        var openApi = new OpenAPI();

        new EntityOpenApiCustomizer(product(List.of())).customise(openApi);

        assertThat(openApi.getComponents()).isNull();
        assertThat(openApi.getPaths()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"name,Name", "unitPrice,Unit price", "orderURL,Order URL", "id,Id", "address2Line,Address2 line"})
    void turnsPropertyNamesIntoLabels(String name, String label) {
        assertThat(EntityOpenApiCustomizer.label(name)).isEqualTo(label);
    }
}
