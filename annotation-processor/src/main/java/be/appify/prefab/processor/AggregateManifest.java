package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.TenantId;
import be.appify.prefab.core.api.PrefabApi;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;
import org.springframework.data.annotation.Id;

/**
 * Manifest for a concrete aggregate or a subtype of a polymorphic aggregate.
 *
 * <p>Shared class and record metadata remains available through the inherited {@link ClassManifest} accessors. This
 * type adds metadata whose meaning is specific to aggregates.</p>
 */
@PrefabApi
public final class AggregateManifest extends ClassManifest {
    private static final Map<TypeElement, AggregateManifest> manifestCache = new ConcurrentHashMap<>();

    private final Optional<VariableManifest> idField;

    private AggregateManifest(ClassManifest manifest) {
        super(manifest);
        this.idField = fields().stream()
                .filter(field -> field.hasAnnotation(Id.class))
                .findFirst();
        if (!manifest.annotationsOfType(Aggregate.class).isEmpty() && idField.isEmpty()) {
            processingEnvironment().getMessager().printMessage(
                    Diagnostic.Kind.ERROR,
                    "[@Aggregate] " + simpleName() + ": aggregates must have exactly one field annotated with @Id.\n"
                            + "Suggested fix: add @Id annotation to the primary key field",
                    element());
        }
    }

    /**
     * Creates an aggregate view of an existing class manifest.
     *
     * @param manifest the class manifest for an aggregate or one of its concrete subtypes
     * @return the aggregate manifest
     */
    static AggregateManifest of(ClassManifest manifest) {
        var typeElement = (TypeElement) manifest.element();
        if (ClassManifest.hasUnresolvedFields(typeElement)) {
            return new AggregateManifest(manifest);
        }
        return manifestCache.computeIfAbsent(typeElement, ignored -> new AggregateManifest(manifest));
    }

    /**
     * Creates an aggregate manifest for a type.
     *
     * @param typeElement the aggregate or concrete subtype
     * @param processingEnvironment the processing environment
     * @return the aggregate manifest
     */
    public static AggregateManifest from(TypeElement typeElement, ProcessingEnvironment processingEnvironment) {
        return of(ClassManifest.of(typeElement, processingEnvironment));
    }

    /**
     * Returns the aggregate identifier field, if present.
     *
     * @return the identifier field
     */
    public Optional<VariableManifest> idField() {
        return idField;
    }

    /**
     * Returns the tenant identifier field, if present.
     *
     * @return the tenant identifier field
     */
    public Optional<VariableManifest> tenantIdField() {
        return fields().stream()
                .filter(field -> field.hasAnnotation(TenantId.class))
                .findFirst();
    }

    /**
     * Returns the owner field, if present.
     *
     * @return the field annotated with {@link Owner}
     */
    public Optional<VariableManifest> ownerField() {
        return fields().stream()
                .filter(field -> field.hasAnnotation(Owner.class))
                .findFirst();
    }

    /**
     * Returns whether commits for this aggregate are asynchronous.
     *
     * @return {@code true} when the aggregate is annotated with {@link AsyncCommit}
     */
    public boolean isAsyncCommit() {
        return element().getAnnotationsByType(AsyncCommit.class).length > 0;
    }
}
