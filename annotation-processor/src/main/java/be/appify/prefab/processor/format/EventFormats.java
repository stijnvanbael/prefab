package be.appify.prefab.processor.format;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.Events;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.TypeManifest;
import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;

/**
 * Resolves the serialization format of {@code @Event} declarations at compile time. The order is: an explicit
 * {@code format}, an explicit (deprecated) {@code serialization}, the compiler option {@value #OPTION}, and
 * {@code JsonFormat}.
 */
public final class EventFormats {
    /** Compiler option that sets the default format of a module, as a fully qualified class name. */
    public static final String OPTION = "prefab.events.format";

    private static final String UNSPECIFIED = SerializationFormat.Unspecified.class.getName().replace('$', '.');
    private static final String JSON = JsonFormat.class.getName();
    private static final String AVRO = "be.appify.prefab.avro.format.AvroFormat";
    private static final Map<String, String> KNOWN_MODULES = Map.of(AVRO, "prefab-avro-processor");

    private EventFormats() {
    }

    /**
     * Resolves the format of each {@code @Event} on the element, in the order of
     * {@code getAnnotationsByType(Event.class)}.
     *
     * @param element the event declaration
     * @param context the processing context
     * @return the fully qualified class names of the formats
     */
    public static List<String> formatsOf(TypeElement element, PrefabContext context) {
        return declarations(element).stream().map(mirror -> resolve(mirror, context)).toList();
    }

    /**
     * Resolves the format of the first {@code @Event} declaration of an event, looking at its supertypes when the
     * event does not declare one itself.
     *
     * @param type    the event type
     * @param context the processing context
     * @return the fully qualified class name of the format
     */
    public static String formatOf(TypeManifest type, PrefabContext context) {
        var carrier = type.asElement().getAnnotationsByType(Event.class).length > 0
                ? type.asElement()
                : type.supertypeWithAnnotation(Event.class).map(TypeManifest::asElement).orElse(type.asElement());
        return formatsOf(carrier, context).stream().findFirst().orElse(defaultFormat(context));
    }

    /**
     * Whether any event declaration on the element resolves to the format.
     *
     * @param element the event declaration
     * @param format  the format class
     * @param context the processing context
     * @return {@code true} if the element declares an event in that format
     */
    public static boolean uses(TypeElement element, Class<? extends SerializationFormat> format,
            PrefabContext context) {
        return formatsOf(element, context).contains(format.getName());
    }

    /**
     * Validates the format declarations of an event: {@code format} and {@code serialization} are mutually exclusive
     * and the format must have a {@link SerializationFormatPlugin} on the processor path.
     *
     * @param element the event declaration
     * @param context the processing context
     * @return whether the declarations are valid
     */
    public static boolean validate(TypeElement element, PrefabContext context) {
        if (declarations(element).stream().anyMatch(mirror ->
                value(mirror, "format").isPresent() && explicitFormat(mirror).isEmpty())
                && context.processingEnvironment().getElementUtils().getTypeElement(AVRO) == null
                && referencesMissingAvroFormat(element, context)) {
            context.logError("Avro events require the prefab-avro runtime module on the compilation classpath. "
                    + "Add prefab-avro to the application's dependencies.", element);
            return false;
        }
        var valid = true;
        for (var mirror : declarations(element)) {
            if (explicitFormat(mirror).isPresent() && explicitSerialization(mirror).isPresent()) {
                context.logError("@Event sets both format and serialization on %s; use format only."
                        .formatted(element.getSimpleName()), element);
                valid = false;
                continue;
            }
            var format = resolve(mirror, context);
            if (!hasPlugin(format, context)) {
                context.logError(("No SerializationFormatPlugin for %s on the annotation processor path. "
                        + "Add %s to the annotation processor path of this module.")
                        .formatted(format, moduleFor(format)), element);
                valid = false;
                continue;
            }
            if (AVRO.equals(format)
                    && context.processingEnvironment().getElementUtils().getTypeElement(format) == null) {
                context.logError(("Avro events require the %s runtime module on the compilation classpath. "
                        + "Add prefab-avro to the application's dependencies.")
                        .formatted(format), element);
                valid = false;
            }
        }
        return valid;
    }

    private static boolean referencesMissingAvroFormat(TypeElement element, PrefabContext context) {
        var trees = Trees.instance(context.processingEnvironment());
        var path = trees.getPath(element);
        if (path == null || !(path.getLeaf() instanceof ClassTree type)) {
            return false;
        }
        var unit = path.getCompilationUnit();
        var imported = unit.getImports().stream()
                .filter(importTree -> !importTree.isStatic())
                .map(importTree -> importTree.getQualifiedIdentifier().toString())
                .anyMatch(name -> name.equals(AVRO) || name.equals("be.appify.prefab.avro.format.*"));
        var samePackage = unit.getPackageName() != null
                && unit.getPackageName().toString().equals("be.appify.prefab.avro.format");
        return Boolean.TRUE.equals(new TreeScanner<Boolean, Void>() {
            @Override
            public Boolean visitAnnotation(AnnotationTree annotation, Void unused) {
                var name = annotation.getAnnotationType().toString();
                if ((name.equals("Event") || name.equals(Event.class.getName()))
                        && annotation.getArguments().stream().anyMatch(argument ->
                        argument instanceof AssignmentTree assignment
                                && assignment.getVariable().toString().equals("format")
                                && assignment.getExpression() instanceof MemberSelectTree member
                                && member.getIdentifier().contentEquals("class")
                                && unresolved(member)
                                && (member.getExpression().toString().equals(AVRO)
                                || (imported || samePackage)
                                && member.getExpression().toString().equals("AvroFormat")))) {
                    return true;
                }
                return super.visitAnnotation(annotation, unused);
            }

            private boolean unresolved(MemberSelectTree member) {
                var memberPath = TreePath.getPath(unit, member.getExpression());
                var type = memberPath == null ? null : trees.getTypeMirror(memberPath);
                return type == null || type.getKind() == TypeKind.ERROR;
            }

            @Override
            public Boolean reduce(Boolean left, Boolean right) {
                return Boolean.TRUE.equals(left) || Boolean.TRUE.equals(right);
            }
        }.scan(type.getModifiers(), null));
    }

    static boolean hasPlugin(String format, PrefabContext context) {
        return pluginFor(format, context).isPresent();
    }

    static Optional<SerializationFormatPlugin> pluginFor(String format, PrefabContext context) {
        return context.plugins().stream()
                .filter(SerializationFormatPlugin.class::isInstance)
                .map(SerializationFormatPlugin.class::cast)
                .filter(plugin -> plugin.formatType().getName().equals(format))
                .findFirst();
    }

    static String moduleFor(String format) {
        return KNOWN_MODULES.getOrDefault(format, "the module that provides a SerializationFormatPlugin for " + format);
    }

    private static String resolve(AnnotationMirror mirror, PrefabContext context) {
        return explicitFormat(mirror)
                .or(() -> explicitSerialization(mirror).map(EventFormats::formatOfSerialization))
                .orElseGet(() -> defaultFormat(context));
    }

    private static String defaultFormat(PrefabContext context) {
        return Optional.ofNullable(context.processingEnvironment().getOptions().get(OPTION))
                .filter(option -> !option.isBlank())
                .orElse(JSON);
    }

    private static String formatOfSerialization(String serialization) {
        return "AVRO".equals(serialization) ? AVRO : JSON;
    }

    private static Optional<String> explicitFormat(AnnotationMirror mirror) {
        return value(mirror, "format")
                .map(AnnotationValue::getValue)
                .filter(DeclaredType.class::isInstance)
                .map(type -> ((TypeElement) ((DeclaredType) type).asElement()).getQualifiedName().toString())
                .filter(name -> !name.equals(UNSPECIFIED));
    }

    private static Optional<String> explicitSerialization(AnnotationMirror mirror) {
        return value(mirror, "serialization")
                .map(AnnotationValue::getValue)
                .filter(VariableElement.class::isInstance)
                .map(constant -> ((VariableElement) constant).getSimpleName().toString());
    }

    static Optional<AnnotationValue> value(AnnotationMirror mirror, String name) {
        return mirror.getElementValues().entrySet().stream()
                .filter(entry -> entry.getKey().getSimpleName().contentEquals(name))
                .<AnnotationValue>map(Map.Entry::getValue)
                .findFirst();
    }

    @SuppressWarnings("unchecked")
    private static List<AnnotationMirror> declarations(Element element) {
        var result = new ArrayList<AnnotationMirror>();
        for (var mirror : element.getAnnotationMirrors()) {
            var name = ((TypeElement) mirror.getAnnotationType().asElement()).getQualifiedName().toString();
            if (name.equals(Event.class.getName())) {
                result.add(mirror);
            } else if (name.equals(Events.class.getName())) {
                value(mirror, "value").map(AnnotationValue::getValue)
                        .ifPresent(nested -> ((List<? extends AnnotationValue>) nested)
                                .forEach(entry -> result.add((AnnotationMirror) entry.getValue())));
            }
        }
        return result;
    }
}
