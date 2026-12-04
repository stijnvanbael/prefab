package be.appify.prefab.processor.operation;

import be.appify.prefab.core.api.PrefabApi;
import com.palantir.javapoet.ClassName;

/**
 * The parent of a child aggregate.
 *
 * @param field        the name of the {@code @Parent} field
 * @param idParameter  the name of the parent id parameter of the generated service methods
 * @param pathVariable the name of the path variable that holds the parent id in REST paths
 * @param type         the parent aggregate type
 * @param plural       the plural name of the parent aggregate
 */
@PrefabApi
public record ParentRef(String field, String idParameter, String pathVariable, ClassName type, String plural) {
}
