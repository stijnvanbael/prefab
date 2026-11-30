package be.appify.prefab.processor.format;

import be.appify.prefab.core.annotations.StreamState;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.processor.PrefabContext;
import java.util.Optional;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;

/**
 * Resolves and validates the format of {@code @StreamState} types at compile time (decision-015). State is JSON unless
 * the type selects another format, so a type without the annotation never reaches a format plugin.
 */
public final class StreamStateFormats {
    private static final String JSON = JsonFormat.class.getName();

    private StreamStateFormats() {
    }

    /**
     * The format of a state type.
     *
     * @param element the state type
     * @param context the processing context
     * @return the binary class name of the format; {@code JsonFormat} when the annotation names none
     */
    public static String formatOf(TypeElement element, PrefabContext context) {
        return mirror(element)
                .flatMap(mirror -> EventFormats.value(mirror, "format"))
                .map(value -> value.getValue())
                .filter(DeclaredType.class::isInstance)
                .map(type -> context.processingEnvironment().getElementUtils()
                        .getBinaryName((TypeElement) ((DeclaredType) type).asElement()).toString())
                .orElse(JSON);
    }

    /**
     * Whether the state type is stored in the given format.
     *
     * @param element the state type
     * @param format  the format class
     * @param context the processing context
     * @return {@code true} if {@code @StreamState} on the type selects that format
     */
    public static boolean uses(
            TypeElement element, Class<? extends SerializationFormat> format, PrefabContext context) {
        return mirror(element).isPresent() && formatOf(element, context).equals(format.getName());
    }

    /**
     * Validates the format of a state type: a plugin for the format must be on the processor path, and the format
     * must decode without transport metadata, because stores carry none.
     *
     * @param element the state type
     * @param context the processing context
     * @return whether the declaration is valid
     */
    public static boolean validate(TypeElement element, PrefabContext context) {
        var format = formatOf(element, context);
        var plugin = EventFormats.pluginFor(format, context);
        if (plugin.isEmpty()) {
            context.logError(("No SerializationFormatPlugin for %s on the annotation processor path. "
                    + "Add %s to the annotation processor path of this module.")
                    .formatted(format, EventFormats.moduleFor(format)), element);
            return false;
        }
        if (plugin.get().requiresMetadata()) {
            context.logError(("@StreamState(format = %s) on %s is not possible: the format needs transport metadata "
                    + "to decode a payload and state stores carry none. Use a format that decodes without "
                    + "metadata, or leave the state as JSON.")
                    .formatted(format, element.getSimpleName()), element);
            return false;
        }
        return true;
    }

    private static Optional<AnnotationMirror> mirror(TypeElement element) {
        return element.getAnnotationMirrors().stream()
                .filter(mirror -> ((TypeElement) mirror.getAnnotationType().asElement()).getQualifiedName()
                        .contentEquals(StreamState.class.getName()))
                .<AnnotationMirror>map(mirror -> mirror)
                .findFirst();
    }
}
