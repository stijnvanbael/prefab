package be.appify.prefab.core.annotations;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormat;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Selects the serialization format in which Prefab Streams stores a state type: the values (and, on Kafka, the keys)
 * of its state stores and changelog topics, and the rows of the Postgres and MongoDB stores of the in-process engine.
 *
 * <p>Without this annotation state is JSON, also when the state type is an {@link Event} in another format, so
 * existing stores keep their encoding. The annotation only affects state that Prefab keeps for the type itself:
 *
 * <ul>
 *   <li>Stores that Kafka Streams rebuilds straight from a topic (a global store of the source type, a source-topic
 *   table) always use the format of that topic. A conflicting {@code @StreamState} fails when the topology is built.
 *   <li>Stores carry no transport metadata, so only formats that decode without it can be used. The annotation
 *   processor rejects a format whose plugin {@code requiresMetadata()}.
 *   <li>Changing the format of an existing store needs a store reset (delete the changelog topic and local state, or
 *   truncate the rows of the engine store); Prefab does not convert stored values.
 *   <li>Generic state types and {@code Aggregation} stores stay JSON.
 * </ul>
 *
 * <p>The format module must be on the annotation processor path, like for {@link Event#format()}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface StreamState {

    /**
     * The format of the state.
     *
     * @return the runtime format class
     */
    Class<? extends SerializationFormat> format() default JsonFormat.class;
}
