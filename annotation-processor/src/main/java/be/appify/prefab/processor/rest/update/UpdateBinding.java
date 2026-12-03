package be.appify.prefab.processor.rest.update;

import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.processor.VariableManifest;
import java.util.List;
import javax.lang.model.element.ExecutableElement;

/** Frontend-neutral information used to generate an update service and request. */
record UpdateBinding(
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
