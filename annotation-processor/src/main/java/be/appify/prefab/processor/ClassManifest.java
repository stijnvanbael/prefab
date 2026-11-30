package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.EventHandler;
import be.appify.prefab.core.annotations.TenantId;
import be.appify.prefab.core.annotations.rest.Parent;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.TypeName;
import java.lang.annotation.Annotation;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.tools.Diagnostic;
import org.springframework.data.annotation.Id;

/** Manifest representing a class in the Prefab domain model. */
public class ClassManifest {
    private static final Map<TypeElement, ClassManifest> manifestCache = new ConcurrentHashMap<>();

    private final ProcessingEnvironment processingEnvironment;
    private final List<VariableManifest> fields;
    private final VariableManifest parent;
    private final TypeManifest type;
    private final boolean isAggregate;
    private final TypeElement typeElement;
    private final VariableManifest idField;
    // Lazy caches for repeated enclosed-element scans. Keys are annotation types.
    private final Map<Class<?>, List<ExecutableElement>> constructorsWithCache = new HashMap<>();
    private final Map<Class<?>, List<ExecutableElement>> methodsWithCache = new HashMap<>();
    private final Map<Class<?>, List<ExecutableElement>> staticMethodsWithCache = new HashMap<>();

    public static ClassManifest of(TypeElement typeElement, ProcessingEnvironment processingEnvironment) {
        if (hasUnresolvedFields(typeElement)) {
            // One or more field types are not yet generated — do not cache; will be rebuilt in the next round.
            return new ClassManifest(typeElement, processingEnvironment);
        }
        return manifestCache.computeIfAbsent(typeElement, type -> new ClassManifest(type, processingEnvironment));
    }


    public static boolean hasUnresolvedFields(TypeElement typeElement) {
        return hasUnresolvedFieldTypes(typeElement)
                || hasUnresolvedEventHandlerParameterTypes(typeElement)
                || UnresolvedAnnotations.existsIn(typeElement);
    }

    private static boolean hasUnresolvedFieldTypes(TypeElement typeElement) {
        return typeElement.getEnclosedElements().stream()
                .filter(VariableElement.class::isInstance)
                .map(VariableElement.class::cast)
                .anyMatch(e -> TypeManifest.containsUnresolvedType(e.asType()));
    }

    private static boolean hasUnresolvedEventHandlerParameterTypes(TypeElement typeElement) {
        return typeElement.getEnclosedElements().stream()
                .filter(ExecutableElement.class::isInstance)
                .map(ExecutableElement.class::cast)
                .filter(e -> e.getAnnotationsByType(EventHandler.class).length > 0)
                .flatMap(e -> e.getParameters().stream())
                .anyMatch(p -> TypeManifest.containsUnresolvedType(p.asType()));
    }

    private ClassManifest(TypeElement typeElement, ProcessingEnvironment processingEnvironment) {
        this.processingEnvironment = processingEnvironment;
        this.fields = getFields(typeElement);
        this.parent = getParent(fields);
        this.type = TypeManifest.of(typeElement.asType(), processingEnvironment);
        this.isAggregate = typeElement.getAnnotationsByType(Aggregate.class).length > 0;
        this.typeElement = typeElement;
        this.idField = getIdField();
        validate(typeElement);
    }

    private VariableManifest getIdField() {
        return fields.stream()
                .filter(field -> field.hasAnnotation(Id.class))
                .findFirst()
                .orElse(null);
    }

    private VariableManifest getParent(List<VariableManifest> fields) {
        var parents = fields.stream()
                .filter(field -> field.type().isSingleValueType() && field.hasAnnotation(Parent.class))
                .toList();
        if (parents.size() > 1) {
            processingEnvironment.getMessager().printMessage(
                    Diagnostic.Kind.ERROR,
                    "[@Parent] " + parents.get(1).name() + ": only one @Parent field is allowed per class.\n"
                            + "Suggested fix: remove @Parent from all but one field",
                    parents.get(1).element());
            return null;
        }
        return parents.isEmpty() ? null : parents.getFirst();
    }

    private void validate(TypeElement typeElement) {
        if (typeElement.getModifiers().contains(Modifier.ABSTRACT)) {
            processingEnvironment.getMessager().printMessage(
                    Diagnostic.Kind.ERROR,
                    "[@Aggregate/@Event] " + typeElement.getSimpleName() + ": class must not be abstract.\n"
                            + "Suggested fix: remove the abstract modifier from the class declaration",
                    typeElement);
        }
        boolean hasConstructor = typeElement.getEnclosedElements()
                .stream()
                .filter(element -> element.getKind() == ElementKind.CONSTRUCTOR
                        && element.getModifiers().contains(Modifier.PUBLIC))
                .anyMatch(element -> {
                    var parameters = getParametersOf(element);
                    return fields.size() == parameters.size() && new HashSet<>(fields).containsAll(parameters);
                });
        if (isAggregate && idField == null) {
            processingEnvironment.getMessager().printMessage(
                    Diagnostic.Kind.ERROR,
                    "[@Aggregate] " + typeElement.getSimpleName() + ": aggregates must have exactly one field annotated with @Id.\n"
                            + "Suggested fix: add @Id annotation to the primary key field",
                    typeElement
            );
        }
        if (!hasConstructor) {
            String message = """
                    [@Aggregate/@Event] %s: class must have a public constructor with all fields as parameters (exact types and names).
                    Suggested fix: add the following constructor to %s:
                    
                        public %s(%s) {
                            %s;
                        }
                    """.formatted(
                    typeElement.getSimpleName(),
                    typeElement.getSimpleName(),
                    simpleName(),
                    fields.stream()
                            .map(field -> "%s %s".formatted(field.type().simpleName(), field.name()))
                            .collect(Collectors.joining(", ")),
                    fields.stream()
                            .map(field -> "this.%s = %s".formatted(field.name(), field.name()))
                            .collect(Collectors.joining(";\n        ")));
            processingEnvironment.getMessager().printMessage(
                    Diagnostic.Kind.ERROR,
                    message,
                    typeElement
            );
        }
    }

    private List<VariableManifest> getFields(TypeElement typeElement) {
        var interfaceMethods = sealedInterfaceMethods(typeElement);
        return typeElement.getEnclosedElements()
                .stream()
                .filter(element -> element.getKind() == ElementKind.FIELD
                        && !element.getModifiers().contains(Modifier.STATIC))
                .map(VariableElement.class::cast)
                .map(element -> VariableManifest.of(element, processingEnvironment))
                .map(field -> mergeAnnotationsFromInterface(field, interfaceMethods))
                .toList();
    }

    private VariableManifest mergeAnnotationsFromInterface(VariableManifest field, List<ExecutableElement> interfaceMethods) {
        return interfaceMethods.stream()
                .filter(m -> m.getSimpleName().toString().equals(field.name()))
                .findFirst()
                .map(method -> field.withAdditionalAnnotations(buildAnnotationManifests(method)))
                .orElse(field);
    }

    private List<ExecutableElement> sealedInterfaceMethods(TypeElement typeElement) {
        return typeElement.getInterfaces().stream()
                .map(iface -> (TypeElement) processingEnvironment.getTypeUtils().asElement(iface))
                .filter(iface -> iface.getAnnotation(Aggregate.class) != null)
                .flatMap(iface -> iface.getEnclosedElements().stream())
                .filter(e -> e.getKind() == ElementKind.METHOD)
                .map(ExecutableElement.class::cast)
                .toList();
    }

    @SuppressWarnings("unchecked")
    private List<AnnotationManifest<?>> buildAnnotationManifests(ExecutableElement method) {
        return method.getAnnotationMirrors().stream()
                .map(mirror -> new AnnotationManifest<>(
                        mirror,
                        processingEnvironment,
                        (Annotation) method.getAnnotation((Class<? extends Annotation>) TypeManifest.of(
                                mirror.getAnnotationType().asElement().asType(),
                                processingEnvironment).asClass())))
                .collect(Collectors.toList());
    }

    private List<VariableManifest> getParametersOf(Element createConstructor) {
        return ((ExecutableElement) createConstructor).getParameters()
                .stream()
                .map(element -> VariableManifest.of(element, processingEnvironment))
                .toList();
    }

    public String qualifiedName() {
        return packageName() + '.' + simpleName();
    }

    public String packageName() {
        return type.packageName();
    }

    public String simpleName() {
        return type.simpleName();
    }

    public String plural() {
        return type.plural();
    }

    public List<VariableManifest> fields() {
        return fields;
    }

    /**
     * The fields a frontend may expose to a client: all fields except those omitted with
     * {@link be.appify.prefab.core.annotations.Omit}.
     *
     * <p>Every frontend builds its representation of an aggregate from this list instead of {@link #fields()}, so a
     * field that must never leave the server is left out of REST responses and of any other frontend alike.
     * Persistence, events and domain logic keep using {@link #fields()}.</p>
     *
     * @return the fields that may be part of responses, in declaration order
     */
    public List<VariableManifest> responseFields() {
        return fields.stream().filter(field -> !field.omittedFromResponses()).toList();
    }

    /**
     * The names of the fields that are omitted from responses.
     *
     * @return the names of the omitted fields, in declaration order
     */
    public List<String> omittedFieldNames() {
        return fields.stream().filter(VariableManifest::omittedFromResponses).map(VariableManifest::name).toList();
    }

    public TypeManifest type() {
        return type;
    }

    /**
     * The processing environment this manifest was created with, for deriving manifests of the class's members.
     *
     * @return the processing environment
     */
    public ProcessingEnvironment processingEnvironment() {
        return processingEnvironment;
    }

    public Element element() {
        return typeElement;
    }

    public Optional<VariableManifest> parent() {
        return Optional.ofNullable(parent);
    }

    public TypeName className() {
        return ClassName.get(packageName(), simpleName());
    }

    public boolean isAggregate() {
        return isAggregate;
    }

    @Override
    public String toString() {
        return type.toString();
    }

    @SuppressWarnings("unchecked")
    public List<ExecutableElement> constructorsWith(Class<? extends Annotation> annotationType) {
        return constructorsWithCache.computeIfAbsent(annotationType, type ->
                typeElement.getEnclosedElements()
                        .stream()
                        .filter(element -> element.getAnnotationsByType((Class<Annotation>) type).length > 0
                                && element.getKind() == ElementKind.CONSTRUCTOR
                                && element.getModifiers().contains(Modifier.PUBLIC))
                        .map(ExecutableElement.class::cast)
                        .toList());
    }

    public <T extends Annotation> Set<T> annotationsOfType(Class<T> annotationType) {
        return Set.of(typeElement.getAnnotationsByType(annotationType));
    }

    @SuppressWarnings("unchecked")
    public List<ExecutableElement> methodsWith(Class<? extends Annotation> annotation) {
        return methodsWithCache.computeIfAbsent(annotation, type ->
                typeElement.getEnclosedElements()
                        .stream()
                        .filter(element -> element.getKind() == ElementKind.METHOD
                                && element.getModifiers().contains(Modifier.PUBLIC))
                        .map(ExecutableElement.class::cast)
                        .filter(element -> element.getAnnotationsByType((Class<Annotation>) type).length > 0)
                        .toList());
    }

    @SuppressWarnings("unchecked")
    public List<ExecutableElement> staticMethodsWith(Class<? extends Annotation> annotation) {
        return staticMethodsWithCache.computeIfAbsent(annotation, type ->
                typeElement.getEnclosedElements()
                        .stream()
                        .filter(element -> element.getKind() == ElementKind.METHOD
                                && element.getModifiers().contains(Modifier.PUBLIC)
                                && element.getModifiers().contains(Modifier.STATIC))
                        .map(ExecutableElement.class::cast)
                        .filter(element -> element.getAnnotationsByType((Class<Annotation>) type).length > 0)
                        .toList());
    }

    public boolean isAsyncCommit() {
        return typeElement.getAnnotationsByType(AsyncCommit.class).length > 0;
    }

    public boolean dependsOn(ClassManifest manifest) {
        return fields.stream().anyMatch(field -> field.dependsOn(manifest.type));
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass())
            return false;
        ClassManifest that = (ClassManifest) o;
        return Objects.equals(type, that.type);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(type);
    }

    public Optional<VariableManifest> idField() {
        return Optional.ofNullable(idField);
    }

    public Optional<VariableManifest> tenantIdField() {
        return fields.stream()
                .filter(field -> field.hasAnnotation(TenantId.class))
                .findFirst();
    }
}
