package be.appify.prefab.spike.frontend;

import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.rest.ExposureResolver;
import com.palantir.javapoet.ClassName;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;

import static org.apache.commons.text.WordUtils.capitalize;

/**
 * Derives the frontend-neutral operations of an aggregate once, from its annotations and the names of the generated
 * application layer. In the target design this lives in the annotation processor and is handed to every frontend.
 *
 * <p>The prototype covers aggregates without a parent and operations without path variables; those add parameters to
 * the service signature and are listed in decision-016 as part of the full model.
 */
public final class AggregateOperations {

    private AggregateOperations() {
    }

    /**
     * Lists the operations of an aggregate in a stable order: create, get by id, list, updates, delete.
     *
     * @param manifest the aggregate
     * @return the operations; empty when the aggregate declares none
     */
    public static List<AggregateOperation> of(AggregateManifest manifest) {
        var type = (TypeElement) manifest.element();
        var application = manifest.packageName() + ".application";
        var operations = new ArrayList<AggregateOperation>();
        manifest.constructorsWith(Create.class).stream().findFirst().ifPresent(constructor -> {
            var create = constructor.getAnnotation(Create.class);
            var request = constructor.getParameters().isEmpty()
                    ? Optional.<ClassName>empty()
                    : Optional.of(ClassName.get(application, "Create%sRequest".formatted(manifest.simpleName())));
            operations.add(new AggregateOperation.Create(request,
                    traits(type, constructor, create.security(), create.exposure())));
        });
        Optional.ofNullable(type.getAnnotation(GetById.class)).ifPresent(getById -> operations.add(
                new AggregateOperation.GetById(traits(type, null, getById.security(), getById.exposure()))));
        Optional.ofNullable(type.getAnnotation(GetList.class)).ifPresent(getList -> operations.add(
                new AggregateOperation.GetList(ClassName.get(application, manifest.simpleName() + "Query"),
                        traits(type, null, getList.security(), getList.exposure()))));
        manifest.methodsWith(Update.class).forEach(method -> operations.add(update(manifest, type, method)));
        Optional.ofNullable(type.getAnnotation(Delete.class)).ifPresent(delete -> operations.add(
                new AggregateOperation.Delete(traits(type, null, delete.security(), delete.exposure()))));
        return List.copyOf(operations);
    }

    private static AggregateOperation update(AggregateManifest manifest, TypeElement type, ExecutableElement method) {
        var update = method.getAnnotation(Update.class);
        var name = method.getSimpleName().toString();
        var request = method.getParameters().isEmpty()
                ? Optional.<ClassName>empty()
                : Optional.of(ClassName.get(manifest.packageName() + ".application",
                        "%s%sRequest".formatted(manifest.simpleName(), capitalize(name))));
        return new AggregateOperation.Update(name, request,
                traits(type, method, update.security(), update.exposure()));
    }

    private static OperationTraits traits(TypeElement type, Element operation, Security security, Exposure exposure) {
        var resolved = ExposureResolver.isPublic(type, exposure) ? Exposure.PUBLIC : Exposure.INTERNAL;
        return new OperationTraits(Access.of(security), resolved, declaredFrontends(operation));
    }

    /**
     * Returns the frontends declared directly on an element.
     *
     * @param element the aggregate type or an operation's constructor or method; {@code null} for a type-level
     *                operation, which has no element of its own
     * @return the declared frontend ids; empty when nothing is declared
     */
    static Set<String> declaredFrontends(Element element) {
        return Optional.ofNullable(element)
                .map(e -> e.getAnnotation(Frontends.class))
                .map(frontends -> Set.of(frontends.value()))
                .orElse(Set.of());
    }
}
