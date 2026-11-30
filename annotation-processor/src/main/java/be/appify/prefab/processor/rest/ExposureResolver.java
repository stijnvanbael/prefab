package be.appify.prefab.processor.rest;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.processor.PrefabContext;
import java.util.Set;
import javax.lang.model.element.TypeElement;

/** Resolves whether an operation is exposed by a frontend. */
public final class ExposureResolver {
    private ExposureResolver() {
    }

    /**
     * Returns whether an operation resolves to public exposure: reachable through a frontend at all.
     *
     * @param aggregateType aggregate declaring the operation
     * @param operationExposure operation-level override
     * @return {@code true} when the operation is public
     */
    public static boolean isPublic(TypeElement aggregateType, Exposure operationExposure) {
        var aggregate = aggregateType.getAnnotation(Aggregate.class);
        if (operationExposure == Exposure.INHERIT) {
            return aggregate == null || aggregate.exposure() == Exposure.PUBLIC;
        }
        return operationExposure == Exposure.PUBLIC;
    }

    /**
     * Returns whether the REST frontend exposes an operation: it is public and either selects REST, or nothing selects
     * frontends and the REST default policy applies (every public operation, unless the application sets
     * {@code -Aprefab.frontend.rest.default=explicit}).
     *
     * @param context the processing context
     * @param aggregateType aggregate declaring the operation
     * @param operationExposure operation-level override
     * @param operationFrontends the {@code frontends} declared on the operation
     * @return {@code true} when REST must generate the operation
     */
    public static boolean isExposed(
            PrefabContext context,
            TypeElement aggregateType,
            Exposure operationExposure,
            String[] operationFrontends
    ) {
        var aggregate = aggregateType.getAnnotation(Aggregate.class);
        var aggregateFrontends = aggregate == null ? Set.<String>of() : Set.of(aggregate.frontends());
        return isPublic(aggregateType, operationExposure)
                && context.frontends().selection(Frontend.REST).selects(Set.of(operationFrontends), aggregateFrontends);
    }
}
