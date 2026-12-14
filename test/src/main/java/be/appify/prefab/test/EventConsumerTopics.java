package be.appify.prefab.test;

import be.appify.prefab.core.annotations.Event;
import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.env.Environment;

/**
 * Resolves the topic a {@link TestEventConsumer} field consumes from: the explicit
 * {@link TestEventConsumer#topic()}, or when it is empty the topic declared by the {@link Event} of the field's
 * event type.
 */
public final class EventConsumerTopics {

    private EventConsumerTopics() {
    }

    /**
     * Resolves the topic of an annotated {@link EventConsumer} field, with property placeholders resolved.
     *
     * @param field       the annotated field
     * @param environment the environment that resolves placeholders
     * @return the topic to consume from
     * @throws IllegalStateException if the topic is implied and the event type declares none or several
     */
    public static String topicOf(Field field, Environment environment) {
        var annotation = AnnotationUtils.getAnnotation(field, TestEventConsumer.class);
        if (annotation == null) {
            throw new IllegalArgumentException("Field %s is not annotated with @TestEventConsumer"
                    .formatted(describe(field)));
        }
        var topic = annotation.topic();
        return environment.resolvePlaceholders(topic.isEmpty() ? declaredTopic(field) : topic);
    }

    private static String declaredTopic(Field field) {
        var eventType = eventType(field);
        var topics = declarations(eventType).flatMap(event -> Arrays.stream(event.topic())).distinct().toList();
        if (topics.size() != 1) {
            throw new IllegalStateException(("Cannot infer the topic of @TestEventConsumer field %s: %s %s. "
                    + "Declare exactly one topic on its @Event or set @TestEventConsumer(topic = \"...\").")
                    .formatted(describe(field), eventType.getTypeName(),
                            topics.isEmpty() ? "declares no @Event topic" : "declares several topics " + topics));
        }
        return topics.getFirst();
    }

    private static Type eventType(Field field) {
        if (field.getGenericType() instanceof ParameterizedType parameterized
                && parameterized.getActualTypeArguments().length == 1) {
            return parameterized.getActualTypeArguments()[0];
        }
        throw new IllegalStateException(("Cannot infer the topic of @TestEventConsumer field %s: declare the "
                + "event type as EventConsumer<EventType> or set @TestEventConsumer(topic = \"...\").")
                .formatted(describe(field)));
    }

    /** The declarations of the type, or when it has none those of its sealed parents. */
    private static Stream<Event> declarations(Type type) {
        var own = ownDeclarations(type);
        if (!own.isEmpty()) {
            return own.stream();
        }
        return sealedParents(rawClass(type)).flatMap(EventConsumerTopics::declarations);
    }

    private static List<Event> ownDeclarations(Type type) {
        var arguments = type instanceof ParameterizedType parameterized
                ? parameterized.getActualTypeArguments() : new Type[0];
        return Arrays.stream(rawClass(type).getAnnotationsByType(Event.class))
                .filter(event -> Arrays.equals(event.typeArguments(), arguments))
                .toList();
    }

    private static Stream<Class<?>> sealedParents(Class<?> type) {
        return Stream.concat(Stream.ofNullable(type.getSuperclass()), Arrays.stream(type.getInterfaces()))
                .filter(Class::isSealed)
                .filter(parent -> Arrays.asList(parent.getPermittedSubclasses()).contains(type));
    }

    private static Class<?> rawClass(Type type) {
        return switch (type) {
            case Class<?> clazz -> clazz;
            case ParameterizedType parameterized -> (Class<?>) parameterized.getRawType();
            default -> throw new IllegalStateException("Unsupported event type " + type.getTypeName());
        };
    }

    private static String describe(Field field) {
        return field.getDeclaringClass().getSimpleName() + "." + field.getName();
    }
}
