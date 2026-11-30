package be.appify.prefab.core.format;

import be.appify.prefab.core.annotations.StreamState;
import java.util.Optional;

/**
 * Looks up the format that a state type declares with {@link StreamState}.
 */
public final class StreamStates {
    private StreamStates() {
    }

    /**
     * The format that a state type names in its {@link StreamState} annotation, whichever it is.
     *
     * @param stateType the state type
     * @return the format class, if the type is annotated
     */
    public static Optional<Class<? extends SerializationFormat>> declaredFormatOf(Class<?> stateType) {
        return Optional.ofNullable(stateType.getAnnotation(StreamState.class))
                .map(StreamState::format);
    }

    /**
     * The format that Prefab Streams uses for the state of a type. Empty when the type does not declare one, in which
     * case state is JSON. A declaration of {@link JsonFormat} counts as no declaration, because JSON state is the
     * default encoding.
     *
     * @param stateType the state type
     * @return the format class, if the type selects another format than JSON
     */
    public static Optional<Class<? extends SerializationFormat>> formatOf(Class<?> stateType) {
        return declaredFormatOf(stateType).filter(format -> !JsonFormat.class.equals(format));
    }
}
