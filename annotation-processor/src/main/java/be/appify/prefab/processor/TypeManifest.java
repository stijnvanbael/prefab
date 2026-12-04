package be.appify.prefab.processor;

import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.processor.error.PrefabProcessingException;
import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.CustomType;
import be.appify.prefab.core.annotations.Doc;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.WildcardTypeName;
import java.lang.annotation.Annotation;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.WildcardType;
import org.javalite.common.Inflector;
import org.springframework.util.ClassUtils;

/**
 * Represents a type manifest, encapsulating information about a type such as its package name, simple name, type parameters, and kind.
 * <p>
 * This class acts as a facade delegating to focused helpers:
 * <ul>
 *   <li>{@link TypeIdentity} – package/name/equality/code-generation helpers</li>
 *   <li>{@link TypeAnnotations} – annotation introspection</li>
 *   <li>{@link TypeMembers} – field/method/enum-constant introspection</li>
 * </ul>
 */
@PrefabApi
public class TypeManifest {
    private static final Map<Class<?>, TypeManifest> manifestByClassCache = new ConcurrentHashMap<>();
    private static final Map<TypeMirror, TypeManifest> manifestByTypeMirrorCache = new ConcurrentHashMap<>();

    private final TypeIdentity identity;
    private final TypeAnnotations annotations;
    private final TypeMembers members;
    private final ElementKind kind;
    private final TypeElement element;
    private final ProcessingEnvironment processingEnvironment;
    private final TypeMirror sourceType;

    private TypeManifest(TypeMirror typeMirror, ProcessingEnvironment processingEnvironment) {
        this.sourceType = typeMirror;
        this.processingEnvironment = processingEnvironment;
        if (typeMirror.getKind() == TypeKind.TYPEVAR) {
            typeMirror = processingEnvironment.getTypeUtils().erasure(typeMirror);
        }
        if (typeMirror.getKind().isPrimitive()) {
            // The kind, not toString(): the string form includes type-use annotations such as @Positive.
            this.identity = new TypeIdentity("", typeMirror.getKind().name().toLowerCase(Locale.ROOT), List.of());
            this.kind = null;
            this.element = null;
        } else if (typeMirror.getKind() == TypeKind.DECLARED || typeMirror.getKind() == TypeKind.ERROR) {
            var declaredType = (DeclaredType) typeMirror;
            this.element = (TypeElement) declaredType.asElement();
            var fullyQualifiedName = element.getQualifiedName().toString();
            // For ERROR types (unresolved), qualifiedName may be empty — fall back to the type's string form.
            if (fullyQualifiedName.isEmpty()) {
                fullyQualifiedName = typeMirror.toString();
            }
            var regexPackageName = fullyQualifiedName.contains(".")
                    ? fullyQualifiedName.replaceAll("\\.[A-Z].+$", "")
                    : "";
            // When the regex finds no [A-Z] boundary (e.g. a lowercase-named type or an unresolved
            // ERROR type whose string form has no uppercase letter), fall back to splitting on the
            // last dot so we never attempt substring(length + 1) out of bounds.
            final String packageName;
            final String simpleName;
            if (regexPackageName.equals(fullyQualifiedName)) {
                var lastDot = fullyQualifiedName.lastIndexOf('.');
                if (lastDot >= 0) {
                    packageName = fullyQualifiedName.substring(0, lastDot);
                    simpleName = fullyQualifiedName.substring(lastDot + 1);
                } else {
                    packageName = "";
                    simpleName = fullyQualifiedName;
                }
            } else {
                packageName = regexPackageName;
                simpleName = regexPackageName.isEmpty()
                        ? fullyQualifiedName
                        : fullyQualifiedName.substring(regexPackageName.length() + 1);
            }
            var parameters = declaredType.getTypeArguments().stream()
                    .map(type -> new TypeManifest(type, processingEnvironment))
                    .toList();
            this.identity = new TypeIdentity(packageName, simpleName, parameters);
            this.kind = element.getKind();
        } else if (typeMirror.getKind() == TypeKind.WILDCARD) {
            var wildcard = (WildcardType) typeMirror;
            var wildcardName = wildcard.getSuperBound() != null
                    ? WildcardTypeName.supertypeOf(TypeName.get(wildcard.getSuperBound()))
                    : WildcardTypeName.subtypeOf(wildcard.getExtendsBound() == null
                            ? TypeName.get(Object.class) : TypeName.get(wildcard.getExtendsBound()));
            this.identity = new TypeIdentity(wildcardName);
            this.kind = null;
            this.element = null;
        } else if (typeMirror.getKind() == TypeKind.ARRAY) {
            // Array types (e.g. float[], Float[], byte[]) are not DECLARED, so we represent them
            // as a plain type with the array notation embedded in the simple name.  They have no
            // TypeElement, but TypeAnnotations/TypeMembers handle null-element gracefully.
            var arrayType = (ArrayType) typeMirror;
            var componentTypeName = arrayType.getComponentType().toString();
            this.identity = new TypeIdentity("", componentTypeName + "[]", List.of());
            this.kind = null;
            this.element = null;
        } else {
            throw new PrefabProcessingException(null, "Prefab",
                    "unsupported type '%s' (%s).".formatted(typeMirror, typeMirror.getKind()),
                    "use a class, record, enum, interface, array or primitive type for fields, parameters and"
                            + " return types of Prefab-managed types",
                    null);
        }
        this.annotations = new TypeAnnotations(element, processingEnvironment);
        this.members = new TypeMembers(element, processingEnvironment);
    }

    private TypeManifest(String packageName, String simpleName, List<TypeManifest> parameters, ElementKind kind,
            ProcessingEnvironment processingEnvironment) {
        this.sourceType = null;
        this.identity = new TypeIdentity(packageName, simpleName, parameters);
        this.kind = kind;
        this.element = null;
        this.processingEnvironment = processingEnvironment;
        this.annotations = new TypeAnnotations(null, processingEnvironment);
        this.members = new TypeMembers(null, processingEnvironment);
    }

    /**
     * Creates a TypeManifest from a Class.
     *
     * @param clazz
     *         the Class representing the type
     * @param processingEnvironment
     *         the processing environment
     * @return a TypeManifest representing the specified class
     */
    public static TypeManifest of(Class<?> clazz, ProcessingEnvironment processingEnvironment) {
        return manifestByClassCache.computeIfAbsent(clazz,
                c -> new TypeManifest(c.getPackageName(), c.getSimpleName(), List.of(), ElementKind.CLASS, processingEnvironment));
    }

    /**
     * Creates a TypeManifest from a TypeMirror.
     *
     * @param typeMirror
     *         the TypeMirror representing the type
     * @param processingEnvironment
     *         the processing environment
     * @return a TypeManifest representing the specified type mirror
     */
    public static TypeManifest of(TypeMirror typeMirror, ProcessingEnvironment processingEnvironment) {
        if (containsUnresolvedType(typeMirror) || containsTypeUseAnnotations(typeMirror)) {
            // Unresolved type (possibly nested in type arguments) generated by another processor in the same round.
            // Or an annotated type: avoid cache keys that may not distinguish type-use annotations.
            return new TypeManifest(typeMirror, processingEnvironment);
        }
        return manifestByTypeMirrorCache.computeIfAbsent(typeMirror, type -> new TypeManifest(type, processingEnvironment));
    }

    private static boolean containsTypeUseAnnotations(TypeMirror mirror) {
        if (!mirror.getAnnotationMirrors().isEmpty()) {
            return true;
        }
        return switch (mirror.getKind()) {
            case DECLARED -> ((DeclaredType) mirror).getTypeArguments().stream()
                    .anyMatch(TypeManifest::containsTypeUseAnnotations);
            case ARRAY -> containsTypeUseAnnotations(((ArrayType) mirror).getComponentType());
            case WILDCARD -> {
                var wildcard = (WildcardType) mirror;
                yield (wildcard.getExtendsBound() != null
                        && containsTypeUseAnnotations(wildcard.getExtendsBound()))
                        || (wildcard.getSuperBound() != null
                        && containsTypeUseAnnotations(wildcard.getSuperBound()));
            }
            default -> false;
        };
    }

    /**
     * Evicts only ERROR-kind (unresolved) entries from the TypeMirror cache.
     * Stable, fully-resolved types are preserved so they do not need to be rebuilt each round.
     * The class-keyed cache never needs eviction because {@link Class} objects are stable.
     */
    static void clearUnresolvedTypeCache() {
        manifestByTypeMirrorCache.keySet().removeIf(TypeManifest::containsUnresolvedType);
    }

    /**
     * Returns true if {@code mirror} is, or transitively contains, an unresolved ({@code ERROR}-kind) type. This covers cases like
     * {@code List<LifecycleSnapshot>} where the outer type is {@code DECLARED} but a type argument is still unresolved.
     */
    public static boolean containsUnresolvedType(TypeMirror mirror) {
        return switch (mirror.getKind()) {
            case ERROR -> true;
            case DECLARED -> ((DeclaredType) mirror).getTypeArguments().stream()
                    .anyMatch(TypeManifest::containsUnresolvedType);
            case ARRAY -> containsUnresolvedType(((ArrayType) mirror).getComponentType());
            case WILDCARD -> {
                var wildcard = (WildcardType) mirror;
                yield (wildcard.getExtendsBound() != null && containsUnresolvedType(wildcard.getExtendsBound()))
                        || (wildcard.getSuperBound() != null && containsUnresolvedType(wildcard.getSuperBound()));
            }
            default -> false;
        };
    }

    public String packageName() {
        return identity.packageName();
    }

    public String simpleName() {
        return identity.simpleName();
    }

    public List<TypeManifest> parameters() {
        return identity.parameters();
    }

    /**
     * Determines whether this exact type use is annotated nullable. An annotation on a generic argument or array
     * component is reported by the corresponding nested {@code TypeManifest}, not by its containing type.
     *
     * @return true when this type use has a {@code Nullable} annotation
     */
    public boolean nullable() {
        return sourceType != null && sourceType.getAnnotationMirrors().stream()
                .anyMatch(annotation -> annotation.getAnnotationType().asElement().getSimpleName()
                        .contentEquals("Nullable"));
    }

    /**
     * Returns the array component type when this manifest represents an array.
     *
     * @return the component type for arrays, otherwise an empty optional
     */
    public Optional<TypeManifest> componentType() {
        return sourceType instanceof ArrayType arrayType
                ? Optional.of(TypeManifest.of(arrayType.getComponentType(), processingEnvironment))
                : Optional.empty();
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof TypeManifest other && identity.equals(other.identity);
    }

    @Override
    public int hashCode() {
        return identity.hashCode();
    }

    @Override
    public String toString() {
        return identity.toString();
    }

    public boolean isEnum() {
        return kind == ElementKind.ENUM;
    }

    public boolean is(Class<?> type) {
        return identity.is(type);
    }

    public TypeName asTypeName() {
        return identity.asTypeName();
    }

    public boolean isStandardType() {
        return identity.isStandardType();
    }

    /**
     * Converts a primitive type to its boxed equivalent; returns itself for non-primitives.
     */
    public TypeManifest asBoxed() {
        return switch (simpleName()) {
            case "byte" -> TypeManifest.of(Byte.class, processingEnvironment);
            case "short" -> TypeManifest.of(Short.class, processingEnvironment);
            case "int" -> TypeManifest.of(Integer.class, processingEnvironment);
            case "long" -> TypeManifest.of(Long.class, processingEnvironment);
            case "double" -> TypeManifest.of(Double.class, processingEnvironment);
            case "float" -> TypeManifest.of(Float.class, processingEnvironment);
            case "boolean" -> TypeManifest.of(Boolean.class, processingEnvironment);
            case "char" -> TypeManifest.of(Character.class, processingEnvironment);
            default -> this;
        };
    }

    public TypeElement asElement() {
        return element;
    }

    /**
     * Returns the processing environment that created this manifest.
     */
    public ProcessingEnvironment processingEnvironment() {
        return processingEnvironment;
    }

    public boolean isRecord() {
        return kind == ElementKind.RECORD;
    }

    public ClassManifest asClassManifest() {
        if (kind != ElementKind.CLASS && kind != ElementKind.RECORD) {
            throw new IllegalStateException("Type %s is not a class".formatted(this));
        }
        return ClassManifest.of(asElement(), processingEnvironment);
    }

    /**
     * Converts the TypeManifest to a Class.
     *
     * @return the Class representation of the type
     */
    public Class<?> asClass() {
        try {
            if (identity.packageName().isEmpty()) {
                return ClassUtils.forName(identity.simpleName(), TypeManifest.class.getClassLoader());
            }
            return TypeManifest.class.getClassLoader().loadClass(identity.fullyQualifiedName());
        } catch (ClassNotFoundException e) {
            throw new PrefabProcessingException(null, "Prefab",
                    "type %s cannot be loaded by the annotation processor.".formatted(identity.fullyQualifiedName()),
                    "types used in annotation attributes that Prefab must load must be compiled before this module"
                            + " or be on the annotation processor path",
                    e);
        }
    }

    /**
     * Retrieves the annotations of the specified type present on the type.
     *
     * @param annotationType
     *         the class of the annotation type
     * @param <T>
     *         the type of the annotation
     * @return a set of annotations of the specified type
     */
    public <T extends Annotation> Set<T> annotationsOfType(Class<T> annotationType) {
        return annotations.annotationsOfType(annotationType);
    }

    /**
     * Returns the human-readable description from a type-level {@code @Doc} annotation, if present.
     *
     * @return an Optional containing the description, or empty if no {@code @Doc} is present
     */
    public Optional<String> doc() {
        return annotationsOfType(Doc.class).stream().findFirst().map(Doc::value);
    }

    /**
     * Returns the plural form of this type's simple name, honouring a custom {@code @Aggregate(plural = ...)} value
     * when present and falling back to {@link Inflector#pluralize(String)} otherwise.
     *
     * @return the plural form of the simple name
     */
    public String plural() {
        return annotationsOfType(Aggregate.class).stream()
                .findFirst()
                .map(Aggregate::plural)
                .filter(plural -> !plural.isBlank())
                .orElseGet(() -> Inflector.pluralize(simpleName()));
    }

    /**
     * Retrieves the inherited annotations of the specified type from the type and its supertypes.
     *
     * @param annotationType
     *         the class of the annotation type
     * @param <T>
     *         the type of the annotation
     * @return a set of inherited annotations of the specified type
     */
    public <T extends Annotation> Set<T> inheritedAnnotationsOfType(Class<T> annotationType) {
        return annotations.inheritedAnnotationsOfType(annotationType);
    }

    /**
     * Finds the first supertype that has the specified annotation.
     *
     * @param annotationType
     *         the class of the annotation type
     * @return an Optional containing the supertype with the specified annotation, or empty if none found
     */
    public Optional<TypeManifest> supertypeWithAnnotation(Class<? extends Annotation> annotationType) {
        return annotations.supertypeWithAnnotation(annotationType);
    }

    /**
     * Retrieves the public methods of the type that are annotated with the specified annotation.
     *
     * @param annotation
     *         the class of the annotation
     * @return a list of public methods annotated with the specified annotation
     */
    public List<ExecutableElement> methodsWith(Class<? extends Annotation> annotation) {
        return members.methodsWith(annotation);
    }

    /**
     * Retrieves the fields of the type.
     *
     * @return a list of VariableManifest representing the fields of the type
     */
    public List<VariableManifest> fields() {
        if (!(sourceType instanceof DeclaredType declared) || parameters().isEmpty()) {
            return members.fields();
        }
        return members.fields().stream().map(field -> {
            if (field.element() == null) {
                return field;
            }
            var resolved = processingEnvironment.getTypeUtils().asMemberOf(declared, field.element());
            return field.withType(TypeManifest.of(resolved, processingEnvironment));
        }).toList();
    }

    /**
     * Retrieves the enum constant values of the type if it is an enum.
     *
     * @return a list of enum constant values, or an empty list if the type is not an enum
     */
    public List<String> enumValues() {
        return members.enumValues();
    }

    /**
     * Checks if the type is sealed.
     *
     * @return true if the type is sealed, false otherwise
     */
    public boolean isSealed() {
        return members.isSealed();
    }

    /**
     * Retrieves the permitted subtypes of the sealed interface.
     *
     * @return a list of TypeManifest representing the permitted subtypes
     */
    public List<TypeManifest> permittedSubtypes() {
        return members.permittedSubtypes();
    }

    /**
     * Checks if the type is a single-value type, i.e. a record with exactly one record component.
     * <p>
     * Any record with a single component is automatically treated as a scalar value wrapper by the Prefab framework. The {@link #fields()}
     * method returns the record's backing fields, which correspond 1:1 to record components.
     * </p>
     *
     * @return true if the type is a record with exactly one component, false otherwise
     */
    public boolean isSingleValueType() {
        return isRecord() && fields().size() == 1;
    }

    /**
     * Returns the name of the accessor method for the single value of this type. For records, the accessor method has the same name as the
     * single record component.
     *
     * @return the accessor method name
     * @throws IllegalStateException
     *         if the type is not a single-value type
     */
    public String singleValueAccessor() {
        if (!isSingleValueType()) {
            throw new IllegalStateException("Type %s is not a single value type".formatted(this));
        }
        return fields().getFirst().name();
    }

    /**
     * Checks whether the type is annotated with {@link CustomType}, meaning the Prefab annotation processor should not attempt automatic
     * database-column or Avro-field mapping for fields of this type.
     *
     * @return {@code true} if the type declares {@code @CustomType}, {@code false} otherwise
     */
    public boolean isCustomType() {
        return !annotationsOfType(CustomType.class).isEmpty();
    }
}
