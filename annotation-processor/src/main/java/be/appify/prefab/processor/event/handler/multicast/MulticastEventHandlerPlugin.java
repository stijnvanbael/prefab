package be.appify.prefab.processor.event.handler.multicast;

import be.appify.prefab.core.annotations.Multicast;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.event.handler.EventHandlerPlugin;
import com.palantir.javapoet.TypeSpec;
import java.lang.annotation.Annotation;
import java.util.stream.Stream;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;

/**
 * Prefab plugin to generate multicast event handlers based on EventHandler.Multicast annotations.
 */
public class MulticastEventHandlerPlugin implements EventHandlerPlugin {
    private final MulticastEventHandlerWriter multicastEventHandlerWriter = new MulticastEventHandlerWriter();
    private PrefabContext context;


    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
    }

    @Override
    public void writeService(AggregateManifest manifest, TypeSpec.Builder builder) {
        multicastEventHandlers(manifest)
                .forEach(handler ->
                        builder.addMethod(
                                multicastEventHandlerWriter.multicastEventHandlerMethod(manifest, handler, context)));
    }

    private Stream<MulticastEventHandlerManifest> multicastEventHandlers(ClassManifest manifest) {
        var typeElement = manifest.type().asElement();
        return typeElement.getEnclosedElements()
                .stream()
                .filter(element -> element.getKind() == ElementKind.METHOD
                        && element.getModifiers().contains(Modifier.PUBLIC))
                .map(ExecutableElement.class::cast)
                .flatMap(element -> Stream.of(element.getAnnotationsByType(Multicast.class))
                        .map(annotation -> {
                            var eventType = getEventType(element, context);
                            return new MulticastEventHandlerManifest(
                                    element,
                                    eventType,
                                    context,
                                    annotation.queryMethod(),
                                    annotation.parameters(),
                                    annotation.failWhenEmpty(),
                                    findStaticCompanion(typeElement, eventType, context).orElse(null)
                            );
                        }));
    }

    @Override
    public Class<? extends Annotation> annotation() {
        return Multicast.class;
    }
}
