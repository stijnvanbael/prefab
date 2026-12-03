package be.appify.prefab.processor.rest.stream;

import be.appify.prefab.core.annotations.operation.Streaming;
import be.appify.prefab.core.problem.NotFoundException;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.TypeSpec;
import java.io.IOException;
import java.time.Duration;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static be.appify.prefab.processor.rest.ControllerUtil.operationAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.pathParameterAnnotation;
import static be.appify.prefab.processor.rest.ControllerUtil.securedAnnotation;
import static org.apache.commons.text.WordUtils.uncapitalize;

/** Writes SSE controller endpoints for the @{code @Streaming} annotation (pull and push models). */
class StreamControllerWriter {

    private static final String SCHEDULE_HEARTBEAT = "scheduleHeartbeat";
    private boolean heartbeatWritten;

    /**
     * Adds the SSE endpoint for a pull-model @{code @Streaming} method (returns {@code Stream<T>}).
     *
     * @param manifest    the aggregate manifest
     * @param builder     the controller TypeSpec builder
     * @param method      the annotated method on the aggregate
     * @param annotation  the @{code @Streaming} annotation
     */
    void addPullStreamEndpoint(ClassManifest manifest, TypeSpec.Builder builder,
            ExecutableElement method, Streaming annotation) {
        var methodName = method.getSimpleName().toString();
        var endpoint = RestEndpointSettings.resolve(method, Streaming.class);
        var idParam = buildIdParameter(manifest);
        var methodBuilder = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC)
                .returns(SseEmitter.class)
                .addParameter(idParam.build())
                .addAnnotation(buildMappingAnnotation(endpoint));
        operationAnnotation("Stream " + methodName + " for " + manifest.simpleName())
                .ifPresent(methodBuilder::addAnnotation);
        securedAnnotation(annotation.security()).ifPresent(methodBuilder::addAnnotation);

        guardParent(methodBuilder, manifest);
        methodBuilder.addStatement("var aggregate = service.getById(id).orElseThrow(() -> new $T(id))",
                NotFoundException.class);
        methodBuilder.addStatement("var emitter = new $T(0L)", SseEmitter.class);
        methodBuilder.addStatement(CodeBlock.of(
                """
                $T.ofVirtual().start(() -> {
                    try (var items = aggregate.$L()) {
                        items.forEach(item -> {
                            try {
                                emitter.send($T.event().name($S).data(item));
                            } catch ($T e) {
                                emitter.completeWithError(e);
                            }
                        });
                        emitter.complete();
                    } catch ($T e) {
                        emitter.completeWithError(e);
                    }
                })""",
                Thread.class, methodName, SseEmitter.class, annotation.event(),
                IOException.class, Exception.class));

        if (annotation.heartbeatSeconds() > 0) {
            methodBuilder.addStatement("$L(emitter, $L)", SCHEDULE_HEARTBEAT, annotation.heartbeatSeconds());
            ensureHeartbeatMethod(builder);
        }
        methodBuilder.addStatement("return emitter");
        builder.addMethod(methodBuilder.build());
    }

    /**
     * Adds the SSE endpoint for a pull-model @{code @Streaming} method returning {@code Flux<T>}.
     *
     * @param manifest    the aggregate manifest
     * @param builder     the controller TypeSpec builder
     * @param method      the annotated method on the aggregate
     * @param annotation  the @{code @Streaming} annotation
     */
    void addPullFluxEndpoint(ClassManifest manifest, TypeSpec.Builder builder,
            ExecutableElement method, Streaming annotation) {
        var methodName = method.getSimpleName().toString();
        var endpoint = RestEndpointSettings.resolve(method, Streaming.class);
        var idParam = buildIdParameter(manifest);
        var methodBuilder = MethodSpec.methodBuilder(methodName)
                .addModifiers(Modifier.PUBLIC)
                .returns(SseEmitter.class)
                .addParameter(idParam.build())
                .addAnnotation(buildMappingAnnotation(endpoint));
        operationAnnotation("Stream " + methodName + " for " + manifest.simpleName())
                .ifPresent(methodBuilder::addAnnotation);
        securedAnnotation(annotation.security()).ifPresent(methodBuilder::addAnnotation);

        guardParent(methodBuilder, manifest);
        methodBuilder.addStatement("var aggregate = service.getById(id).orElseThrow(() -> new $T(id))",
                NotFoundException.class);
        methodBuilder.addStatement("var emitter = new $T(0L)", SseEmitter.class);
        methodBuilder.addStatement(CodeBlock.of(
                """
                aggregate.$L().subscribe(
                    item -> {
                        try {
                            emitter.send($T.event().name($S).data(item));
                        } catch ($T e) {
                            emitter.completeWithError(e);
                        }
                    },
                    emitter::completeWithError,
                    emitter::complete)""",
                methodName, SseEmitter.class, annotation.event(), IOException.class));

        if (annotation.heartbeatSeconds() > 0) {
            methodBuilder.addStatement("$L(emitter, $L)", SCHEDULE_HEARTBEAT, annotation.heartbeatSeconds());
            ensureHeartbeatMethod(builder);
        }
        methodBuilder.addStatement("return emitter");
        builder.addMethod(methodBuilder.build());
    }

    /**
     * Adds the SSE connect endpoint for the push model plus an {@code @Autowired} stream publisher field.
     *
     * @param manifest   the aggregate manifest
     * @param builder    the controller TypeSpec builder
     * @param method the annotated method
     * @param publisherClassName the generated shared stream publisher
     */
    void addPushStreamEndpoint(ClassManifest manifest, TypeSpec.Builder builder, ExecutableElement method,
            ClassName publisherClassName) {
        var annotation = method.getAnnotation(Streaming.class);
        var endpoint = RestEndpointSettings.resolve(method, Streaming.class);
        var publisherFieldName = uncapitalize(publisherClassName.simpleName());

        builder.addField(FieldSpec.builder(publisherClassName, publisherFieldName, Modifier.PRIVATE)
                .addAnnotation(Autowired.class)
                .build());

        var idParam = buildIdParameter(manifest);
        var methodBuilder = MethodSpec.methodBuilder("stream")
                .addModifiers(Modifier.PUBLIC)
                .returns(SseEmitter.class)
                .addParameter(idParam.build())
                .addAnnotation(buildMappingAnnotation(endpoint));
        operationAnnotation("Stream " + manifest.simpleName()).ifPresent(methodBuilder::addAnnotation);
        securedAnnotation(annotation.security()).ifPresent(methodBuilder::addAnnotation);

        guardParent(methodBuilder, manifest);
        methodBuilder.addStatement("service.getById(id).orElseThrow(() -> new $T(id))",
                NotFoundException.class);
        methodBuilder.addStatement(
                "var emitter = $T.subscribe($L, id)",
                ClassName.get("be.appify.prefab.core.stream", "SseStreams"), publisherFieldName);
        if (annotation.heartbeatSeconds() > 0) {
            methodBuilder.addStatement("$L(emitter, $L)", SCHEDULE_HEARTBEAT, annotation.heartbeatSeconds());
            ensureHeartbeatMethod(builder);
        }
        methodBuilder.addStatement("return emitter");

        builder.addMethod(methodBuilder.build());
    }

    private AnnotationSpec buildMappingAnnotation(RestEndpointSettings.Settings endpoint) {
        return AnnotationSpec.builder(RequestMapping.class)
                .addMember("method", "$T.$N", RequestMethod.class, endpoint.method())
                .addMember("path", "$S", "/{id}" + endpoint.path())
                .addMember("produces", "$T.TEXT_EVENT_STREAM_VALUE", MediaType.class)
                .build();
    }

    /** Streams of a child aggregate are only reachable through the parent it belongs to. */
    private static void guardParent(MethodSpec.Builder method, ClassManifest manifest) {
        manifest.parent().ifPresent(parent -> {
            var variable = ControllerUtil.parentPathVariable(parent);
            method.addParameter(ParameterSpec.builder(String.class, variable)
                    .addAnnotation(PathVariable.class)
                    .build());
            method.beginControlFlow("if (!service.$N($N, id))", ControllerUtil.BELONGS_TO_PARENT, variable)
                    .addStatement("throw new $T(id)", NotFoundException.class)
                    .endControlFlow();
        });
    }

    private ParameterSpec.Builder buildIdParameter(ClassManifest manifest) {
        var idParam = ParameterSpec.builder(String.class, "id")
                .addAnnotation(PathVariable.class);
        pathParameterAnnotation("The " + manifest.simpleName() + " ID").ifPresent(idParam::addAnnotation);
        return idParam;
    }

    private void ensureHeartbeatMethod(TypeSpec.Builder builder) {
        if (!heartbeatWritten) {
            builder.addMethod(scheduleHeartbeatMethod());
            heartbeatWritten = true;
        }
    }

    private MethodSpec scheduleHeartbeatMethod() {
        return MethodSpec.methodBuilder(SCHEDULE_HEARTBEAT)
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC)
                .addParameter(SseEmitter.class, "emitter")
                .addParameter(int.class, "intervalSeconds")
                .addStatement(CodeBlock.of(
                        """
                        $T.ofVirtual().start(() -> {
                            while (true) {
                                try {
                                    $T.sleep($T.ofSeconds(intervalSeconds));
                                    emitter.send($T.event().name("ping").data("{}"));
                                } catch ($T e) {
                                    $T.currentThread().interrupt();
                                    return;
                                } catch ($T | $T e) {
                                    return;
                                }
                            }
                        })""",
                        Thread.class, Thread.class, Duration.class, SseEmitter.class,
                        InterruptedException.class, Thread.class, IOException.class, IllegalStateException.class))
                .build();
    }
}
