package be.appify.prefab.processor.event.handler.multicast;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.error.NameSuggestions;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import org.springframework.context.event.EventListener;

import static org.apache.commons.text.WordUtils.capitalize;
import static org.apache.commons.text.WordUtils.uncapitalize;

class MulticastEventHandlerWriter {
    MethodSpec multicastEventHandlerMethod(ClassManifest manifest, MulticastEventHandlerManifest eventHandler, PrefabContext context) {
        var event = eventHandler.eventType();
        var method = MethodSpec.methodBuilder(eventHandler.methodName())
                .addModifiers(Modifier.PUBLIC);
        if (event.inheritedAnnotationsOfType(Event.class).isEmpty()) {
            method.addAnnotation(EventListener.class);
        }
        method.addParameter(event.asTypeName(), "event");

        var repositoryName = manifest.simpleName() + "Repository";
        var arguments = java.util.Arrays.stream(eventHandler.paramMapping())
                .map(param -> {
                    var accessor = accessorFor(eventHandler, param).orElse(null);
                    if (accessor == null) {
                        context.logError(NameSuggestions.withHint("Cannot find property '%s' on event %s."
                                        .formatted(param, eventHandler.eventType().simpleName()),
                                        param, propertyNames(eventHandler)),
                                eventHandler.methodElement());
                        return CodeBlock.of("null");
                    }
                    return CodeBlock.of("event.$L()", accessor);
                })
                .collect(Collectors.toList());

        return method.addStatement("var aggregates = $N.$L($L)",
                        uncapitalize(repositoryName),
                        eventHandler.queryMethod(),
                        CodeBlock.join(arguments, ", "))
                .addCode(generateEmptyAggregatesHandling(manifest, eventHandler, repositoryName))
                .addStatement("""
                                $N.saveAll(aggregates.stream()
                                    .map(aggregate -> {
                                        $L
                                        return aggregate;
                                    }).toList())""",
                        uncapitalize(repositoryName),
                        Objects.equals(eventHandler.returnType(), manifest.type())
                                ? CodeBlock.of("aggregate = aggregate.$L(event);", eventHandler.methodName())
                                : CodeBlock.of("aggregate.$L(event);", eventHandler.methodName()))
                .build();
    }

    private List<String> propertyNames(MulticastEventHandlerManifest eventHandler) {
        var eventElement = eventHandler.eventType().asElement();
        if (eventElement == null) {
            return List.of();
        }
        return eventElement.getEnclosedElements().stream()
                .filter(element -> element.getKind() == ElementKind.FIELD)
                .map(element -> element.getSimpleName().toString())
                .toList();
    }

    private Optional<String> accessorFor(MulticastEventHandlerManifest eventHandler, String property) {
        var eventElement = eventHandler.eventType().asElement();
        if (eventElement == null) {
            return Optional.empty();
        }
        return eventElement.getEnclosedElements().stream()
                .filter(element -> element.getKind() == ElementKind.METHOD)
                .map(ExecutableElement.class::cast)
                .filter(method -> method.getParameters().isEmpty()
                        && method.getModifiers().contains(Modifier.PUBLIC)
                        && !method.getModifiers().contains(Modifier.STATIC)
                        && method.getReturnType().getKind() != TypeKind.VOID)
                .filter(method -> method.getSimpleName().contentEquals(property))
                .map(method -> method.getSimpleName().toString())
                .findFirst()
                .or(() -> eventElement.getEnclosedElements().stream()
                        .filter(element -> element.getKind() == ElementKind.FIELD)
                        .map(VariableElement.class::cast)
                        .filter(field -> field.getSimpleName().contentEquals(property))
                        .map(field -> eventHandler.eventType().isRecord()
                                ? field.getSimpleName().toString()
                                : "get" + capitalize(field.getSimpleName().toString()))
                        .findFirst());
    }

    private CodeBlock generateEmptyAggregatesHandling(
            ClassManifest manifest,
            MulticastEventHandlerManifest eventHandler,
            String repositoryName
    ) {
        if (eventHandler.staticCompanionMethodName() != null) {
            return CodeBlock.of("""
                    if (aggregates.isEmpty()) {
                        $N.save($T.$L(event));
                        return;
                    }
                    """,
                    uncapitalize(repositoryName),
                    manifest.type().asTypeName(),
                    eventHandler.staticCompanionMethodName());
        }
        if (!eventHandler.failWhenEmpty()) {
            return CodeBlock.of("""
                    if (aggregates.isEmpty()) {
                        return;
                    }
                    """);
        }
        return CodeBlock.of("""
                if (aggregates.isEmpty()) {
                    throw new $T("No aggregates found for event: " + event);
                }
                """, IllegalStateException.class);
    }
}
