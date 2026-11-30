package be.appify.prefab.processor.event.sns;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.EventHandlerConfig;
import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.domain.MessageLineage;
import be.appify.prefab.core.sns.SqsSubscriptionRequest;
import be.appify.prefab.core.sns.SqsSubscriptions;
import be.appify.prefab.processor.CaseUtil;
import be.appify.prefab.processor.OutputTargetFileOutput;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.event.ConsumerWriterSupport;
import be.appify.prefab.processor.event.EventBindings;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeSpec;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;

import static be.appify.prefab.core.annotations.EventHandlerConfig.Util.hasCustomDeadLetterTopic;
import static be.appify.prefab.core.annotations.EventHandlerConfig.Util.hasCustomRetries;
import static be.appify.prefab.processor.event.ConsumerWriterSupport.concurrencyExpression;
import static be.appify.prefab.processor.event.TopicExpressions.isExpression;
import static java.util.stream.Collectors.groupingBy;
import static javax.lang.model.element.Modifier.FINAL;
import static javax.lang.model.element.Modifier.PRIVATE;
import static javax.lang.model.element.Modifier.PUBLIC;
import static javax.lang.model.element.Modifier.STATIC;
import static org.apache.commons.lang3.StringUtils.uncapitalize;

class SqsSubscriberWriter {
    private static final ConsumerWriterSupport support = new ConsumerWriterSupport(Event.Platform.SNS_SQS);
    private final PrefabContext context;

    SqsSubscriberWriter(PrefabContext context) {
        this.context = context;
    }

    void writeSqsSubscriber(
            TypeManifest owner,
            List<ExecutableElement> eventHandlers
    ) {
        var fileWriter = new OutputTargetFileOutput(context, "infrastructure.sns", OutputTarget.MAIN);

        var name = "%sSqsSubscriber".formatted(owner.simpleName());
        var packageName = TypeManifest.of(eventHandlers.getFirst().getEnclosingElement().asType(),
                context.processingEnvironment()).packageName();
        fileWriter.setOriginatingElements(Stream.concat(
                        Stream.of(owner.asElement()),
                        eventHandlers.stream().map(handler -> support.rootEventType(handler, context).asElement()))
                .distinct()
                .toArray(TypeElement[]::new));
        var type = TypeSpec.classBuilder(name)
                .addAnnotation(Component.class)
                .addModifiers(PUBLIC)
                .addField(FieldSpec.builder(Logger.class, "log", PRIVATE, STATIC, FINAL)
                        .initializer("$T.getLogger($T.class)", ClassName.get(LoggerFactory.class),
                                ClassName.get(packageName + ".infrastructure.sns", name))
                        .build())
                .addField(FieldSpec.builder(MessageLineage.class, "messageLineage", PRIVATE, FINAL).build())
                .addField(FieldSpec.builder(Executor.class, "executor", PRIVATE, FINAL)
                        .build());

        var fields = support.addFields(eventHandlers, context, type);
        addEventHandlers(eventHandlers, type);
        var topicList = eventHandlers.stream()
                .map(e -> EventBindings.annotationFor(support.rootEventType(e, context)).topic())
                .flatMap(Arrays::stream)
                .distinct()
                .toList();
        var uniqueNames = buildUniqueNames(topicList, eventHandlers);
        type.addMethod(constructor(topicList, uniqueNames, owner, fields, eventHandlers));
        fileWriter.writeFile(packageName, name, type.build());
    }

    private void addEventHandlers(
            List<ExecutableElement> allEventHandlers,
            TypeSpec.Builder type
    ) {
        var eventHandlersByEventType = allEventHandlers.stream()
                .collect(groupingBy(e -> support.rootEventType(e, context)));
        for (Map.Entry<TypeManifest, List<ExecutableElement>> eventHandlersForEvent : eventHandlersByEventType.entrySet()) {
            var eventType = eventHandlersForEvent.getKey();
            var method = MethodSpec.methodBuilder("on%s".formatted(
                            eventType.simpleName().replace(".", "") + EventBindings.suffix(eventType)))
                    .addModifiers(PRIVATE)
                    .addParameter(eventType.asTypeName(), "event")
                    .addStatement("log.debug($S, event)", "Received event {}");
            support.writeEventHandler(context, type, eventHandlersForEvent, eventType, method);
        }
    }

    private List<String> buildUniqueNames(
            List<String> topics,
            List<ExecutableElement> eventHandlers
    ) {
        var bases = topics.stream()
                .map(t -> uncapitalize(support.eventTypeOf(eventHandlers, context, t).simpleName().replace(".", "")))
                .toList();
        Map<String, Long> counts = bases.stream().collect(Collectors.groupingBy(b -> b, Collectors.counting()));
        Map<String, Integer> seenIndex = new HashMap<>();
        var result = new ArrayList<String>(topics.size());
        for (var base : bases) {
            if (counts.get(base) > 1) {
                int idx = seenIndex.merge(base, 0, Integer::sum);
                seenIndex.put(base, idx + 1);
                result.add(base + idx);
            } else {
                result.add(base);
            }
        }
        return result;
    }

    private MethodSpec constructor(
            List<String> topics,
            List<String> uniqueNames,
            TypeManifest owner,
            Set<FieldSpec> fields,
            List<ExecutableElement> eventHandlers
    ) {
        var constructor = MethodSpec.constructorBuilder().addModifiers(PUBLIC);
        var config = owner.inheritedAnnotationsOfType(EventHandlerConfig.class).stream().findFirst().orElse(null);
        var concurrency = concurrencyExpression(owner);
        if (concurrency.matches("\\$\\{.+}")) {
            constructor.addParameter(ParameterSpec.builder(String.class, "concurrency")
                    .addAnnotation(AnnotationSpec.builder(Value.class)
                            .addMember("value", "$S", concurrency)
                            .build())
                    .build());
        }
        constructor.addStatement("executor = $T.newFixedThreadPool($L)", ClassName.get(Executors.class),
                concurrency.matches("\\$\\{.+}") ? "Integer.parseInt(concurrency)" : concurrency);
        fields.forEach(field -> constructor.addParameter(ParameterSpec.builder(field.type(), field.name()).build()));
        constructor.addParameter(MessageLineage.class, "messageLineage");
        constructor.addParameter(SqsSubscriptions.class, "sqsUtil");
        if (hasCustomRetries(config)) {
            if (config.retryLimit().matches("\\$\\{.+}")) {
                constructor.addParameter(configParameter(Integer.class, "maxRetries", config.retryLimit()));
            }
            if (config.minimumBackoffMs().matches("\\$\\{.+}")) {
                constructor.addParameter(configParameter(Long.class, "initialRetryInterval", config.minimumBackoffMs()));
            }
            if (config.maximumBackoffMs().matches("\\$\\{.+}")) {
                constructor.addParameter(configParameter(Long.class, "maxRetryInterval", config.maximumBackoffMs()));
            }
            if (config.backoffMultiplier().matches("\\$\\{.+}")) {
                constructor.addParameter(configParameter(Double.class, "backoffMultiplier", config.backoffMultiplier()));
            }
        }
        if (hasCustomDeadLetterTopic(config) && isExpression(config.deadLetterTopic())) {
            constructor.addParameter(configParameter(String.class, "deadLetterTopic", config.deadLetterTopic()));
        }
        fields.forEach(field -> constructor.addStatement("this.$L = $L", field.name(), field.name()));
        constructor.addStatement("this.messageLineage = messageLineage");
        for (int i = 0; i < topics.size(); i++) {
            addTopic(owner, eventHandlers, topics.get(i), uniqueNames.get(i), constructor);
        }
        return constructor.build();
    }

    private void addTopic(
            TypeManifest owner,
            List<ExecutableElement> eventHandlers,
            String topic,
            String uniqueBaseName,
            MethodSpec.Builder constructor
    ) {
        for (var eventType : support.subscriptionTypes(eventHandlers, context, topic)) {
            addSubscription(owner, eventType, topic, uniqueBaseName, constructor);
        }
    }

    private void addSubscription(TypeManifest owner, TypeManifest eventType, String topic, String uniqueBaseName,
                                 MethodSpec.Builder constructor) {
        var eventName = eventType.simpleName().replace(".", "") + EventBindings.suffix(eventType);
        var topicReference = isExpression(topic) ? CodeBlock.of("topic") : CodeBlock.of("$S", topic);
        var eventHandlerConfig = owner.inheritedAnnotationsOfType(EventHandlerConfig.class).stream().findFirst().orElse(null);
        var handler = context.configuration().observationsEnabled()
                ? CodeBlock.of("event -> this.on$L(event, $L)", eventName, topicReference)
                : CodeBlock.of("this::on$L", eventName);
        var handlerInvocation = context.configuration().observationsEnabled()
                ? CodeBlock.of("this.on$L(event, $L)", eventName, topicReference)
                : CodeBlock.of("this.on$L(event)", eventName);
        var subscribe = CodeBlock.of("""
                        sqsUtil.subscribe(new $T($L, $L, $L, $L)
                        .withExecutor(executor)
                        .withLineageConsumer((event, metadata) ->
                                messageLineage.runWithIncoming(metadata.attributes(), () -> $L))$L)""",
                ParameterizedTypeName.get(ClassName.get(SqsSubscriptionRequest.class),
                        eventType.asTypeName()),
                topicReference,
                eventType.parameters().isEmpty()
                        ? CodeBlock.of("$S", CaseUtil.toKebabCase(owner.simpleName()) + "-on-" + CaseUtil.toKebabCase(eventName))
                        : EventBindings.subscriptionName(owner, eventType, topicReference),
                EventBindings.typeReference(eventType.asTypeName()),
                handler,
                handlerInvocation,
                deadLetterConfig(eventHandlerConfig));
        if (isExpression(topic)) {
            var topicsVariableName = uniqueBaseName + EventBindings.suffix(eventType) + "Topics";
            constructor.addParameter(configParameter(String[].class, topicsVariableName, topic));
            constructor.beginControlFlow("for (var topic : $L)", topicsVariableName)
                    .addStatement(subscribe)
                    .endControlFlow();
        } else {
            constructor.addStatement(subscribe);
        }
    }

    private static ParameterSpec configParameter(Class<?> type, String name, String value) {
        return ParameterSpec.builder(type, name)
                .addAnnotation(AnnotationSpec.builder(Value.class)
                        .addMember("value", "$S", value)
                        .build())
                .build();
    }

    private static CodeBlock deadLetterConfig(EventHandlerConfig eventHandlerConfig) {
        if (eventHandlerConfig != null) {
            var codeBlock = CodeBlock.builder();
            if (hasCustomDeadLetterTopic(eventHandlerConfig)) {
                codeBlock.add(CodeBlock.of("""
                                
                                .withDeadLetterQueueName($L)""",
                        isExpression(eventHandlerConfig.deadLetterTopic())
                                ? "deadLetterTopic"
                                : CodeBlock.of("$S", eventHandlerConfig.deadLetterTopic())
                ));
            } else if (!eventHandlerConfig.deadLetteringEnabled()) {
                codeBlock.add(CodeBlock.of("""
                        
                        .withDeadLetterQueueName(null)"""));
            }
            if (hasCustomRetries(eventHandlerConfig)) {
                codeBlock.add(CodeBlock.of("""
                                
                                .withRetryTemplate(new $T($T.builder()
                                        .maxRetries($L)
                                        .delay($T.ofMillis($L))
                                        .maxDelay($T.ofMillis($L))
                                        .multiplier($L)
                                        .build()))""",
                        RetryTemplate.class,
                        RetryPolicy.class,
                        eventHandlerConfig.retryLimit().matches("\\$\\{.+}") ? "maxRetries" : eventHandlerConfig.retryLimit(),
                        Duration.class,
                        eventHandlerConfig.minimumBackoffMs().matches("\\$\\{.+}")
                                ? "initialRetryInterval"
                                : eventHandlerConfig.minimumBackoffMs() + "L",
                        Duration.class,
                        eventHandlerConfig.maximumBackoffMs().matches("\\$\\{.+}")
                                ? "maxRetryInterval"
                                : eventHandlerConfig.maximumBackoffMs() + "L",
                        eventHandlerConfig.backoffMultiplier().matches("\\$\\{.+}")
                                ? "backoffMultiplier"
                                : eventHandlerConfig.backoffMultiplier()
                ));
            }
            return codeBlock.build();
        }
        return CodeBlock.of("");
    }
}
