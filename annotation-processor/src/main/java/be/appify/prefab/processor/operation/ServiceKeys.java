package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
import be.appify.prefab.core.annotations.operation.Parent;
import be.appify.prefab.core.annotations.operation.RequestGroup;
import be.appify.prefab.core.annotations.operation.ServiceKey;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.api.PrefabInternal;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import java.lang.annotation.Annotation;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.util.ElementFilter;

/** Resolves service keys from frontend-neutral operation declarations. */
@PrefabInternal
public final class ServiceKeys {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");

    private ServiceKeys() {
    }

    /**
     * Returns the service key names in parameter order: parameters annotated with {@code @ServiceKey}, an upsert
     * lookup key, and the {@linkplain #inferred inferred} route keys of a standalone operation.
     *
     * @param operation the operation declaration
     * @return the service key names
     */
    public static Set<String> names(ExecutableElement operation) {
        var binding = operation.getAnnotation(CreateOrUpdate.class);
        var inferred = inferred(operation);
        var names = new LinkedHashSet<String>();
        operation.getParameters().stream()
                .filter(parameter -> parameter.getAnnotation(ServiceKey.class) != null
                        || binding != null && parameter.getSimpleName().contentEquals(binding.lookupKey())
                        || inferred.contains(parameter.getSimpleName().toString()))
                .map(parameter -> parameter.getSimpleName().toString())
                .forEach(names::add);
        return names;
    }

    /**
     * Returns the keys of a standalone create or update that its route declares, so that they need no
     * {@code @ServiceKey}: a {@code String} parameter named like a placeholder of the operation's REST path.
     *
     * <p>Nothing is inferred where a placeholder is a shared request field instead (a request group, a polymorphic
     * variant or an upsert pair), for reserved names, or for the generated parent identifier.
     *
     * @param operation the operation declaration
     * @return the inferred key names, empty when the operation does not qualify
     */
    public static Set<String> inferred(ExecutableElement operation) {
        var kind = operationKind(operation);
        if (kind == null || !(operation.getEnclosingElement() instanceof TypeElement owner)
                || !standalone(operation, owner)) {
            return Set.of();
        }
        var placeholders = new LinkedHashSet<String>();
        var matcher = PLACEHOLDER.matcher(RestEndpointSettings.resolve(operation, kind).path());
        while (matcher.find()) {
            placeholders.add(matcher.group(1));
        }
        var names = new LinkedHashSet<String>();
        operation.getParameters().stream()
                .filter(ServiceKeys::isString)
                .map(parameter -> parameter.getSimpleName().toString())
                .filter(placeholders::contains)
                .filter(name -> !isReserved(name) && !(kind == Update.class && name.equals("id")))
                .filter(name -> !isParent(owner, name))
                .forEach(names::add);
        return names;
    }

    /**
     * Checks whether an update is the named update of a {@code @CreateOrUpdate} constructor of its type.
     *
     * @param operation the update method
     * @return whether a create-or-update constructor pairs with it
     */
    public static boolean isPairedUpdate(ExecutableElement operation) {
        return operation.getAnnotation(Update.class) != null
                && operation.getEnclosingElement() instanceof TypeElement owner
                && ElementFilter.constructorsIn(owner.getEnclosedElements()).stream()
                .map(constructor -> constructor.getAnnotation(CreateOrUpdate.class))
                .anyMatch(binding -> binding != null && operation.getSimpleName().contentEquals(binding.update()));
    }

    /**
     * Checks names used internally by generated service methods.
     *
     * @param name a proposed service-key name
     * @return whether the name is reserved
     */
    public static boolean isReserved(String name) {
        return name.equals("aggregate") || name.equals("request");
    }

    private static Class<? extends Annotation> operationKind(ExecutableElement operation) {
        if (operation.getAnnotation(Create.class) != null) {
            return Create.class;
        }
        return operation.getAnnotation(Update.class) != null ? Update.class : null;
    }

    private static boolean standalone(ExecutableElement operation, TypeElement owner) {
        return operation.getAnnotation(CreateOrUpdate.class) == null
                && operation.getAnnotation(RequestGroup.class) == null
                && !isPairedUpdate(operation)
                && !isPolymorphicVariant(owner);
    }

    private static boolean isPolymorphicVariant(TypeElement owner) {
        return Stream.concat(owner.getInterfaces().stream(), Stream.of(owner.getSuperclass()))
                .filter(DeclaredType.class::isInstance)
                .map(type -> ((DeclaredType) type).asElement())
                .anyMatch(supertype -> supertype.getAnnotation(Aggregate.class) != null);
    }

    private static boolean isParent(TypeElement owner, String name) {
        return ElementFilter.fieldsIn(owner.getEnclosedElements()).stream()
                .filter(field -> field.getAnnotation(Parent.class) != null)
                .map(field -> field.getSimpleName().toString())
                .anyMatch(parent -> name.equals(parent) || name.equals(parent + "Id"));
    }

    private static boolean isString(VariableElement parameter) {
        return parameter.asType() instanceof DeclaredType type
                && type.asElement() instanceof TypeElement element
                && element.getQualifiedName().contentEquals("java.lang.String");
    }
}
