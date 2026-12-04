package be.appify.prefab.processor.rest.update;

import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.processor.VariableManifest;
import java.util.List;
import javax.lang.model.element.ExecutableElement;

/**
 * Frontend-neutral information used to generate an update service and request.
 *
 * @param operationName domain operation name
 * @param parameters all domain parameters
 * @param requestParameters parameters represented in the shared request
 * @param pathParameters explicitly declared service keys
 * @param aggregateParameters parameters referring to aggregates
 * @param parentEntityParameters parent parameters requiring entity lookup
 * @param stateful whether the operation mutates its aggregate
 * @param asyncCommit whether the operation uses asynchronous commit
 * @param security operation security metadata
 * @param element declaring method
 */
public record UpdateBinding(
        String operationName,
        List<VariableManifest> parameters,
        List<VariableManifest> requestParameters,
        List<VariableManifest> pathParameters,
        List<VariableManifest> aggregateParameters,
        List<VariableManifest> parentEntityParameters,
        boolean stateful,
        boolean asyncCommit,
        Security security,
        ExecutableElement element) {
}
