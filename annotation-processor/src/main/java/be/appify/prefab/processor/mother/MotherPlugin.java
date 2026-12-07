package be.appify.prefab.processor.mother;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.domain.BinaryUpload;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.PrefabPlugin;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.event.EventBindings;
import be.appify.prefab.processor.event.EventPlatformPluginSupport;
import be.appify.prefab.processor.format.FormatPrecisions;
import be.appify.prefab.processor.operation.CreateOrUpdateBinding;
import be.appify.prefab.processor.operation.ServiceKeys;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;

import static org.apache.commons.text.WordUtils.capitalize;

/**
 * Plugin that generates Object Mother classes for request records and @Event-annotated types.
 */
public class MotherPlugin implements PrefabPlugin {

    private PrefabContext context;
    private final Set<String> writtenTypes = Collections.synchronizedSet(new HashSet<>());

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> manifests, List<PolymorphicAggregateManifest> polymorphicManifests) {
        var writer = new MotherWriter(context, writtenTypes, FormatPrecisions.coarsestOfModule(context));

        manifests.forEach(manifest -> writeRequestMothers(manifest, writer));
        writeEventMothers(writer);
    }

    private void writeEventMothers(MotherWriter writer) {
        context.eventElements().forEach(element -> {
            var isAvscGenerated = EventPlatformPluginSupport.isAvscGeneratedRecord(element);
            var preferredElement = isAvscGenerated ? avscContractInterface(element) : element;
            var outputTarget = context.getOutputTargetFor(preferredElement, MotherPlugin.class);
            context.withOutputTarget(outputTarget, () -> writeEventMother(element, preferredElement, isAvscGenerated, writer));
        });
    }

    private void writeEventMother(TypeElement element, TypeElement preferredElement, boolean isAvscGenerated, MotherWriter writer) {
        if (!element.getTypeParameters().isEmpty()) {
            EventBindings.typesOf(element, context)
                    .forEach(type -> writer.writeEventMother(type, preferredElement, isAvscGenerated));
            return;
        }
        var type = TypeManifest.of(element.asType(), context.processingEnvironment());
        if (type.isSealed()) {
            type.permittedSubtypes().forEach(subtype -> {
                if (subtype.isRecord()) {
                    writer.writeEventMother(subtype, preferredElement, isAvscGenerated);
                }
            });
        } else if (type.isRecord()) {
            writer.writeEventMother(type, preferredElement, isAvscGenerated);
        }
    }

    private void writeRequestMothers(ClassManifest manifest, MotherWriter writer) {
        var preferredElement = manifest.type().asElement();

        manifest.constructorsWith(Create.class).forEach(ctor -> {
            var parentName = manifest.parent()
                    .filter(parent -> !parent.type().parameters().isEmpty())
                    .map(VariableManifest::name);
            var pathVarNames = manifest instanceof AggregateManifest aggregate
                    ? CreateOrUpdateBinding.updateOf(aggregate, ctor)
                            .map(update -> CreateOrUpdateBinding.keys(ctor, update, parentName))
                            .orElseGet(() -> ServiceKeys.names(ctor))
                    : ServiceKeys.names(ctor);
            var params = parametersOf(ctor).stream()
                    .filter(p -> parentName.map(n -> !n.equals(p.name())).orElse(true))
                    .filter(p -> !pathVarNames.contains(p.name()))
                    .map(p -> isAggregateTyped(p) ? p.withType(String.class).withName(p.name() + "Id") : p)
                    .map(p -> isBinaryTyped(p) ? p.withType(BinaryUpload.class) : p)
                    .toList();
            if (!params.isEmpty()) {
                var name = "Create%sRequest".formatted(manifest.simpleName());
                writer.writeRequestMother(name, manifest.packageName(), params, preferredElement);
            }
        });

        manifest.methodsWith(Update.class).forEach(method -> {
            var pathVarNames = ServiceKeys.names(method);
            var opName = capitalize(method.getSimpleName().toString());
            var name = "%s%sRequest".formatted(manifest.simpleName(), opName);
            var parentName = manifest.parent()
                    .filter(parent -> !parent.type().parameters().isEmpty())
                    .map(VariableManifest::name);
            var params = parametersOf(method).stream()
                    .filter(p -> !isAggregateTyped(p))
                    .filter(p -> parentName.map(n -> !n.equals(p.name())).orElse(true))
                    .filter(p -> !pathVarNames.contains(p.name()))
                    .map(p -> isBinaryTyped(p) ? p.withType(BinaryUpload.class) : p)
                    .toList();
            if (!params.isEmpty()) {
                writer.writeRequestMother(name, manifest.packageName(), params, preferredElement);
            }
        });
    }

    private boolean isAggregateTyped(VariableManifest param) {
        return !param.type().annotationsOfType(Aggregate.class).isEmpty();
    }

    private boolean isBinaryTyped(VariableManifest param) {
        return param.type().is(Binary.class);
    }

    private List<VariableManifest> parametersOf(ExecutableElement element) {
        return element.getParameters().stream()
                .map(p -> VariableManifest.of(p, context.processingEnvironment()))
                .toList();
    }

    private static TypeElement avscContractInterface(TypeElement element) {
        return element.getInterfaces().stream()
                .map(iface -> (TypeElement) ((DeclaredType) iface).asElement())
                .filter(iface -> iface.getAnnotation(Avsc.class) != null)
                .findFirst()
                .orElse(element);
    }
}
