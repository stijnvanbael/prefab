package be.appify.prefab.processor.operation;

import be.appify.prefab.core.api.PrefabApi;
import java.util.List;

/**
 * The generated service method an operation delegates to.
 *
 * @param service    the simple name of the generated service the method belongs to, such as {@code TodoService}
 * @param method     the service method name
 * @param parameters the method's parameters in declaration order
 */
@PrefabApi
public record ServiceBinding(String service, String method, List<ServiceParameter> parameters) {

    /** Copies the parameters so that the record stays immutable. */
    public ServiceBinding {
        parameters = List.copyOf(parameters);
    }

    /**
     * Returns the parameters that play a role.
     *
     * @param role the role to look for
     * @return the matching parameters in declaration order
     */
    public List<ServiceParameter> parametersWith(ParameterRole role) {
        return parameters.stream().filter(parameter -> parameter.role() == role).toList();
    }
}
