package be.appify.prefab.rest;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Schema;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springdoc.core.customizers.OpenApiCustomizer;

/**
 * Adds the {@code x-prefab-*} vendor extensions of one aggregate or view to the OpenAPI document. Everything is
 * optional: an entity whose schema is not in the document is skipped, and consumers that ignore vendor extensions see
 * the same document as before.
 */
public final class EntityOpenApiCustomizer implements OpenApiCustomizer {
    static final String AGGREGATE = "x-prefab-aggregate";
    static final String KIND = "x-prefab-kind";
    static final String VIEW_OF = "x-prefab-view-of";
    static final String SEARCHABLE = "x-prefab-searchable";
    static final String SORTABLE = "x-prefab-sortable";
    static final String DEFAULT_SORT = "x-prefab-default-sort";
    static final String TITLE_FIELD = "x-prefab-title-field";

    private static final Pattern WORD_BOUNDARY = Pattern.compile("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])");

    private final EntityOpenApiMetadata metadata;

    /**
     * Creates a customizer for one entity.
     *
     * @param metadata the metadata to publish
     */
    public EntityOpenApiCustomizer(EntityOpenApiMetadata metadata) {
        this.metadata = metadata;
    }

    @Override
    public void customise(OpenAPI openApi) {
        markOperations(openApi);
        var schemas = openApi.getComponents() == null ? null : openApi.getComponents().getSchemas();
        if (schemas != null && schemas.get(metadata.schema()) != null) {
            customiseSchema(schemas.get(metadata.schema()));
        }
    }

    // Operations are tagged with the entity name by the generated controllers
    private void markOperations(OpenAPI openApi) {
        if (openApi.getPaths() == null) {
            return;
        }
        openApi.getPaths().values().forEach(path -> path.readOperations().stream()
                .filter(operation -> operation.getTags() != null && operation.getTags().contains(metadata.name()))
                .forEach(operation -> operation.addExtension(AGGREGATE, metadata.name())));
    }

    private void customiseSchema(Schema<?> schema) {
        schema.addExtension(AGGREGATE, metadata.name());
        schema.addExtension(KIND, metadata.kind().value());
        metadata.viewOf().ifPresent(aggregate -> schema.addExtension(VIEW_OF, aggregate));
        metadata.titleField().ifPresent(field -> schema.addExtension(TITLE_FIELD, field));
        if (metadata.defaultSort().size() == 1) {
            schema.addExtension(DEFAULT_SORT, metadata.defaultSort().getFirst());
        } else if (!metadata.defaultSort().isEmpty()) {
            schema.addExtension(DEFAULT_SORT, metadata.defaultSort());
        }
        if (schema.getProperties() != null) {
            schema.getProperties().forEach((name, property) -> {
                flag(property, name, metadata.searchable(), SEARCHABLE);
                flag(property, name, metadata.sortable(), SORTABLE);
                if (property.getTitle() == null) {
                    property.setTitle(label(name));
                }
            });
        }
    }

    private static void flag(Schema<?> property, String name, List<String> names, String extension) {
        if (names.contains(name)) {
            property.addExtension(extension, true);
        }
    }

    /**
     * Turns a property name into a human-readable label: {@code unitPrice} becomes {@code Unit price}.
     *
     * @param name the property name
     * @return the label
     */
    static String label(String name) {
        var words = WORD_BOUNDARY.split(name);
        var label = new StringBuilder();
        for (var word : words) {
            var isAcronym = word.length() > 1 && word.equals(word.toUpperCase(Locale.ROOT));
            label.append(label.isEmpty() ? "" : " ")
                    .append(isAcronym || label.isEmpty() ? word : word.toLowerCase(Locale.ROOT));
        }
        return label.isEmpty() ? name : label.substring(0, 1).toUpperCase(Locale.ROOT) + label.substring(1);
    }
}
