package be.appify.prefab.rest;

import java.util.List;
import java.util.Optional;

/**
 * Metadata Prefab knows about an aggregate or view that the OpenAPI document does not carry by itself. The annotation
 * processor generates one instance per exposed entity; {@link EntityOpenApiCustomizer} publishes it as
 * {@code x-prefab-*} vendor extensions.
 *
 * @param name        the entity name: the simple name of the aggregate or view, also the tag of its operations
 * @param schema      the name of the entity's schema in {@code components.schemas}
 * @param kind        what the entity is
 * @param viewOf      the aggregate a view reads from, for a {@link Kind#VIEW}
 * @param searchable  the properties matched by the full-text search parameter
 * @param sortable    the properties a client can sort the list on
 * @param defaultSort the sort of the list when a client does not sort, in Spring {@code sort} syntax such as
 *                    {@code name,asc}, in order of precedence
 * @param titleField  the property that identifies an item to a person
 */
public record EntityOpenApiMetadata(
        String name,
        String schema,
        Kind kind,
        Optional<String> viewOf,
        List<String> searchable,
        List<String> sortable,
        List<String> defaultSort,
        Optional<String> titleField
) {

    /** Copies the lists so that the record stays immutable. */
    public EntityOpenApiMetadata {
        searchable = List.copyOf(searchable);
        sortable = List.copyOf(sortable);
        defaultSort = List.copyOf(defaultSort);
    }

    /** What an entity is, published as {@code x-prefab-kind}. */
    public enum Kind {
        /** A regular aggregate. */
        AGGREGATE,
        /** A read-only {@code @ViewOf} view. */
        VIEW,
        /** An aggregate declared {@code Exposure.INTERNAL} that still exposes an operation explicitly. */
        INTERNAL;

        /**
         * The value of {@code x-prefab-kind}.
         *
         * @return the lower-case name
         */
        public String value() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }
}
