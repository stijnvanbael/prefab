package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Omit;
import be.appify.prefab.core.annotations.Transient;
import be.appify.prefab.core.api.PrefabApi;
import java.lang.annotation.Annotation;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.VariableElement;
import org.springframework.data.annotation.Id;

/**
 * Manifest representing a variable (field, method parameter, etc.) in the code being processed.
 */
@PrefabApi
public class VariableManifest {
    private static final Map<VariableElement, VariableManifest> manifestCache = new ConcurrentHashMap<>();

    private final VariableElement element;
    private final TypeManifest type;
    private final String name;
    private final List<? extends AnnotationManifest<?>> annotations;
    private final ProcessingEnvironment processingEnvironment;
    private final boolean additionalNullableTypeUse;

    private VariableManifest(VariableElement variableElement, ProcessingEnvironment processingEnvironment) {
        this(
                variableElement,
                TypeManifest.of(variableElement.asType(), processingEnvironment),
                variableElement.getSimpleName().toString(),
                variableElement.getAnnotationMirrors().stream()
                        .map(annotationMirror ->
                                new AnnotationManifest<>(annotationMirror,
                                        processingEnvironment,
                                        resolveAnnotation(variableElement, annotationMirror, processingEnvironment)))
                        .toList(),
                processingEnvironment,
                false
        );
    }

    /**
     * Constructs a VariableManifest from a VariableElement.
     *
     * @param variableElement
     *         the variable element to construct the manifest from
     * @param processingEnvironment
     *         the processing environment
     * @return a VariableManifest representing the given variable element
     */
    public static VariableManifest of(VariableElement variableElement, ProcessingEnvironment processingEnvironment) {
        if (TypeManifest.containsUnresolvedType(variableElement.asType())) {
            // Type (or a type argument) is unresolved — do not cache; will be re-resolved in the next processing round.
            return new VariableManifest(variableElement, processingEnvironment);
        }
        var isRecordComponent = variableElement.getKind() == ElementKind.RECORD_COMPONENT;
        var isRecordField = variableElement.getKind() == ElementKind.FIELD
                && variableElement.getEnclosingElement() != null
                && variableElement.getEnclosingElement().getKind() == ElementKind.RECORD;
        if (isRecordComponent || isRecordField) {
            // Record metadata can be completed over rounds (especially in incremental IDE compilers).
            // Use a fresh snapshot to avoid serving stale nullability/annotation data from previous rounds.
            return new VariableManifest(variableElement, processingEnvironment);
        }
        return manifestCache.computeIfAbsent(variableElement, variable -> new VariableManifest(variable, processingEnvironment));
    }


    /**
     * Constructs a VariableManifest from a method element, using the method's return type as the variable type
     * and the method's simple name as the variable name. Intended for sealed interface abstract methods annotated
     * with {@code @Parent}.
     *
     * @param method
     *         the method element to construct the manifest from
     * @param processingEnvironment
     *         the processing environment
     * @return a VariableManifest representing the given method
     */
    @SuppressWarnings("unchecked")
    public static VariableManifest ofMethod(ExecutableElement method, ProcessingEnvironment processingEnvironment) {
        var type = TypeManifest.of(method.getReturnType(), processingEnvironment);
        var name = method.getSimpleName().toString();
        var annotations = method.getAnnotationMirrors().stream()
                .map(mirror -> new AnnotationManifest<>(
                        mirror,
                        processingEnvironment,
                        (Annotation) method.getAnnotation((Class<? extends Annotation>) TypeManifest.of(
                                mirror.getAnnotationType().asElement().asType(),
                                processingEnvironment).asClass())))
                .toList();
        return new VariableManifest(null, type, name, annotations, processingEnvironment, false);
    }

    private VariableManifest(
            VariableElement element,
            TypeManifest type,
            String name,
            List<? extends AnnotationManifest<?>> annotations,
            ProcessingEnvironment processingEnvironment,
            boolean additionalNullableTypeUse
    ) {
        this.element = element;
        this.type = type;
        this.name = name;
        this.annotations = annotations;
        this.processingEnvironment = processingEnvironment;
        this.additionalNullableTypeUse = additionalNullableTypeUse;
    }

    @SuppressWarnings("unchecked")
    private static Annotation resolveAnnotation(
            VariableElement variableElement,
            AnnotationMirror annotationMirror,
            ProcessingEnvironment processingEnvironment
    ) {
        return variableElement.getAnnotation((Class<? extends Annotation>) TypeManifest.of(
                annotationMirror.getAnnotationType().asElement().asType(),
                processingEnvironment).asClass());
    }

    /**
     * Gets the type manifest of the variable.
     *
     * @return the type manifest
     */
    public TypeManifest type() {
        return type;
    }

    /**
     * Gets the name of the variable.
     *
     * @return the variable name
     */
    public String name() {
        return name;
    }

    /**
     * Gets the underlying VariableElement.
     *
     * @return the variable element
     */
    public VariableElement element() {
        return element;
    }

    /**
     * Gets the list of annotation manifests on the variable.
     *
     * @return the list of annotation manifests
     */
    public List<? extends AnnotationManifest<?>> annotations() {
        return annotations;
    }

    /**
     * Determines if the variable is nullable.
     *
     * @return true if the variable is annotated with {@code @Nullable}, false otherwise
     */
    public boolean nullable() {
        return !isPrimitive()
                && (additionalNullableTypeUse
                || type.nullable()
                || annotations.stream().anyMatch(this::isNullableAnnotation))
                && annotations.stream().noneMatch(annotation -> annotation.type().is(Id.class));
    }

    private boolean isNullableAnnotation(AnnotationManifest<?> annotation) {
        return "Nullable".equals(annotation.type().simpleName());
    }

    @Override
    public String toString() {
        return type + " " + name;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof VariableManifest other
                && type.equals(other.type)
                && name.equals(other.name);
    }

    @Override
    public int hashCode() {
        return 31 * type().hashCode() + 17 * name().hashCode();
    }

    /**
     * Creates a new VariableManifest with the specified type.
     *
     * @param type
     *         the new type class
     * @return a VariableManifest with the new type
     */
    public VariableManifest withType(Class<?> type) {
        return new VariableManifest(element, TypeManifest.of(type, processingEnvironment), name, annotations,
                processingEnvironment, additionalNullableTypeUse);
    }

    /**
     * Replaces the resolved type while preserving source annotations and identity.
     *
     * @param type substituted member type
     * @return the resolved variable
     */
    public VariableManifest withType(TypeManifest type) {
        return new VariableManifest(element, type, name, annotations, processingEnvironment, additionalNullableTypeUse);
    }

    VariableManifest withAdditionalNullableTypeUse(boolean nullableTypeUse) {
        return nullableTypeUse && !additionalNullableTypeUse
                ? new VariableManifest(element, type, name, annotations, processingEnvironment, true)
                : this;
    }

    /**
     * Creates a new VariableManifest with the specified name.
     *
     * @param newName
     *         the new name
     * @return a VariableManifest with the new name
     */
    public VariableManifest withName(String newName) {
        return new VariableManifest(element, type, newName, annotations, processingEnvironment,
                additionalNullableTypeUse);
    }

    /**
     * Creates a new VariableManifest with additional annotations merged in. Annotations already present on this
     * variable (by type) are not replaced; only genuinely new annotation types from {@code extra} are added.
     *
     * @param extra
     *         additional annotations to merge
     * @return a VariableManifest with the merged annotation list, or {@code this} if nothing new was added
     */
    public VariableManifest withAdditionalAnnotations(List<? extends AnnotationManifest<?>> extra) {
        var existingTypes = annotations.stream()
                .map(a -> a.type().simpleName())
                .collect(java.util.stream.Collectors.toSet());
        var newAnnotations = extra.stream()
                .filter(a -> !existingTypes.contains(a.type().simpleName()))
                .toList();
        if (newAnnotations.isEmpty()) {
            return this;
        }
        var merged = java.util.stream.Stream.concat(annotations.stream(), newAnnotations.stream()).toList();
        return new VariableManifest(element, type, name, merged, processingEnvironment, additionalNullableTypeUse);
    }

    /**
     * Checks if the variable has the specified annotation.
     *
     * @param annotationClass
     *         the annotation class to check for
     * @return true if the annotation is present, false otherwise
     */
    public boolean hasAnnotation(Class<?> annotationClass) {
        return annotations.stream()
                .anyMatch(annotation -> annotation.type().is(annotationClass));
    }

    /**
     * Gets the annotation manifest for the specified annotation class.
     *
     * @param annotationClass
     *         the annotation class to retrieve
     * @param <A>
     *         the type of the annotation
     * @return an Optional containing the AnnotationManifest if present, or empty if not
     */
    @SuppressWarnings("unchecked")
    public <A extends Annotation> Optional<AnnotationManifest<A>> getAnnotation(Class<A> annotationClass) {
        return annotations.stream()
                .filter(annotation -> annotation.type().is(annotationClass))
                .findFirst()
                .map(annotation -> (AnnotationManifest<A>) annotation);
    }

    /**
     * Determines whether the variable is excluded from database persistence metadata.
     *
     * @return {@code true} when either Prefab's transient annotation or Spring Data's transient annotation is present
     */
    public boolean isTransient() {
        return hasAnnotation(Transient.class) || hasAnnotation(org.springframework.data.annotation.Transient.class);
    }

    /**
     * Determines whether the variable is kept out of everything a frontend sends to a client.
     *
     * <p>This is the single question every frontend asks before it exposes a field: the REST response record, and the
     * equivalent output of any other frontend. Use {@link ClassManifest#responseFields()} to list the fields that may
     * be exposed.</p>
     *
     * @return {@code true} when the variable is annotated with {@link Omit}
     */
    public boolean omittedFromResponses() {
        return hasAnnotation(Omit.class);
    }

    /**
     * Determines whether clients may supply the variable although it is omitted from responses.
     *
     * @return {@code true} when the variable is annotated with {@code @Omit(writeOnly = true)}
     */
    public boolean writeOnly() {
        return getAnnotation(Omit.class).map(omit -> omit.value().writeOnly()).orElse(false);
    }

    /**
     * Determines if the variable's type depends on the specified type.
     *
     * @param type
     *         the type manifest to check dependency against
     * @return true if the variable's type depends on the specified type, false otherwise
     */
    public boolean dependsOn(TypeManifest type) {
        return this.type == type
                || (this.type.isRecord() && this.type.asClassManifest().fields().stream()
                .anyMatch(field -> field.dependsOn(type)))
                || (this.type.isSingleValueType() && !this.type.parameters().isEmpty() && this.type.parameters().getFirst() == type)
                || (this.type.is(List.class) && this.type.parameters().getFirst().asClassManifest()
                .dependsOn(type.asClassManifest()));
    }

    /**
     * Determines if the variable's type is a primitive type.
     *
     * @return true if the type is primitive, false otherwise
     */
    public boolean isPrimitive() {
        return type.packageName().isEmpty() && switch (type.simpleName()) {
            case "int", "long", "double", "float", "boolean", "char", "byte", "short" -> true;
            default -> false;
        };
    }
}
