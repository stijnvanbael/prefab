package be.appify.prefab.processor.observation;

import be.appify.prefab.core.messaging.IncomingMessage;
import be.appify.prefab.processor.PrefabContext;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.TypeName;
import io.micrometer.observation.Observation;

/**
 * Adds Micrometer observations to generated service and event-consumer methods.
 */
public final class ObservationCodeWriter {
    private static final String SERVICE_OBSERVATION_NAME = "prefab.service.operation";
    private static final String CONSUMER_OBSERVATION_NAME = "prefab.event.consume";

    /**
     * Key under which the aggregate ID is stored on the observation context. It is not a tag: only the logging
     * context reads it, and only when the application opts in to aggregate IDs in the MDC.
     */
    static final String AGGREGATE_ID_CONTEXT_KEY = "prefab.aggregateId";

    /**
     * Tags that identify a generated consumer observation.
     */
    public record ConsumerMetadata(String aggregate, String eventType) {
    }

    private record ObservationMetadata(
            String name,
            String aggregate,
            String operation,
            String eventType,
            boolean includeTopic
    ) {
    }

    private ObservationCodeWriter() {
    }

    /**
     * Wraps a generated service operation when observations are enabled.
     */
    public static MethodSpec serviceMethod(PrefabContext context, MethodSpec method, String aggregate) {
        return wrap(context, method, new ObservationMetadata(
                SERVICE_OBSERVATION_NAME, aggregate, method.name(), null, false));
    }

    /**
     * Wraps a generated event consumer invocation when observations are enabled.
     */
    public static MethodSpec consumerMethod(PrefabContext context, MethodSpec method, ConsumerMetadata metadata) {
        return wrap(context, method, new ObservationMetadata(
                CONSUMER_OBSERVATION_NAME, metadata.aggregate(), null, metadata.eventType(), true));
    }

    private static MethodSpec wrap(PrefabContext context, MethodSpec method, ObservationMetadata metadata) {
        if (!context.configuration().observationsEnabled()) {
            return method;
        }

        var observationVariable = uniqueVariableName(method, "prefabObservation");
        var scopeVariable = uniqueVariableName(method, "prefabObservationScope");
        var builder = MethodSpec.methodBuilder(method.name())
                .addJavadoc(method.javadoc())
                .addAnnotations(method.annotations())
                .addModifiers(method.modifiers())
                .addTypeVariables(method.typeVariables())
                .returns(method.returnType())
                .addParameters(method.parameters())
                .varargs(method.varargs())
                .addExceptions(method.exceptions());
        if (metadata.includeTopic()) {
            // A consumer continues the trace of the publisher: the context carries the headers of the message.
            builder.addStatement("var $N = $T.createNotStarted($S, $T::receiverContext, observationRegistry)",
                    observationVariable, Observation.class, metadata.name(), IncomingMessage.class);
        } else {
            builder.addStatement("var $N = $T.createNotStarted($S, observationRegistry)",
                    observationVariable, Observation.class, metadata.name());
        }
        builder.addStatement("$N.lowCardinalityKeyValue($S, $S)",
                observationVariable, "aggregate", metadata.aggregate());

        if (metadata.operation() != null) {
            builder.addStatement("$N.lowCardinalityKeyValue($S, $S)",
                    observationVariable, "operation", metadata.operation());
        }
        if (metadata.eventType() != null) {
            builder.addStatement("$N.lowCardinalityKeyValue($S, $S)",
                    observationVariable, "event.type", metadata.eventType());
        }
        if (metadata.includeTopic()) {
            builder.addStatement("$N.lowCardinalityKeyValue($S, topic)", observationVariable, "topic");
        }

        if (targetsAggregate(method)) {
            builder.addStatement("$N.getContext().put($S, id)", observationVariable, AGGREGATE_ID_CONTEXT_KEY);
        }

        builder.addStatement("$N.lowCardinalityKeyValue($S, $S)", observationVariable, "outcome", "success")
                .addStatement("$N.start()", observationVariable)
                // The scope makes what runs inside, such as a published event, a child of this observation.
                .addStatement("var $N = $N.openScope()", scopeVariable, observationVariable)
                .beginControlFlow("try")
                .addCode(method.code())
                .endControlFlow()
                .beginControlFlow("catch ($T | $T error)", RuntimeException.class, Error.class)
                .addStatement("$N.error(error)", observationVariable)
                .addStatement("$N.lowCardinalityKeyValue($S, $S)", observationVariable, "outcome", "error")
                .addStatement("throw error")
                .endControlFlow()
                .beginControlFlow("finally")
                .addStatement("$N.close()", scopeVariable)
                .addStatement("$N.stop()", observationVariable)
                .endControlFlow();

        return builder.build();
    }

    private static boolean targetsAggregate(MethodSpec method) {
        return method.parameters().stream()
                .anyMatch(parameter -> parameter.name().equals("id")
                        && parameter.type().equals(TypeName.get(String.class)));
    }

    private static String uniqueVariableName(MethodSpec method, String base) {
        var methodCode = method.code().toString();
        var parameterNames = method.parameters().stream().map(parameter -> parameter.name()).toList();
        var variable = base;
        while (parameterNames.contains(variable) || methodCode.contains(variable)) {
            variable += "_";
        }
        return variable;
    }
}
