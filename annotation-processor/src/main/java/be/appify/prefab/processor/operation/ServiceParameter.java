package be.appify.prefab.processor.operation;

import be.appify.prefab.core.api.PrefabApi;
import com.palantir.javapoet.TypeName;

/**
 * A parameter of a generated service method.
 *
 * @param role the role the parameter plays
 * @param name the parameter name in the service method
 * @param type the parameter type
 */
@PrefabApi
public record ServiceParameter(ParameterRole role, String name, TypeName type) {
}
