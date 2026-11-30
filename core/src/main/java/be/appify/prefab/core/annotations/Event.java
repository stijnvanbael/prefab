package be.appify.prefab.core.annotations;

import be.appify.prefab.core.format.SerializationFormat;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.annotation.Repeatable;

/** Annotate an event class to specify its messaging topic, platform, producer, and serialization format. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(Events.class)
public @interface Event {
    /**
     * Concrete class arguments bound positionally to the event's type parameters.
     *
     * @return the concrete arguments; empty for non-generic events
     */
    Class<?>[] typeArguments() default {};

    /**
     * The topic(s) the event is published to or should be consumed from.
     *
     * @return The topic(s) the event is published to or should be consumed from.
     */
    String[] topic();

    /**
     * Controls which of the registered topics this event is published to.
     * Defaults to {@link PublishTo#FIRST} for backward compatibility.
     *
     * @return the publish-to strategy
     */
    PublishTo publishTo() default PublishTo.FIRST;

    /**
     * The messaging platform used for the event. The default is to derive the platform from the application
     * configuration.
     *
     * @return The messaging platform used for the event.
     */
    Platform platform() default Platform.DERIVED;

    /**
     * The serialization format of the event: the class of a {@link SerializationFormat}, such as
     * {@code JsonFormat.class} or {@code AvroFormat.class}. The module that provides the format must be on the
     * classpath of the application and of the annotation processor.
     *
     * <p>The format of an event is resolved in this order:
     * <ol>
     *   <li>an explicit {@code format};</li>
     *   <li>an explicit {@link #serialization()} ({@code JSON} is {@code JsonFormat}, {@code AVRO} is
     *       {@code AvroFormat});</li>
     *   <li>the compiler option {@code -Aprefab.events.format=<fully qualified class name>}, which sets the default
     *       of a module;</li>
     *   <li>{@code JsonFormat}.</li>
     * </ol>
     * Setting both {@code format} and {@code serialization} is a compile error, and so is a format whose module has no
     * matching processor plugin on the annotation processor path.
     *
     * @return the format class, {@code SerializationFormat.Unspecified} to resolve it as described above
     */
    Class<? extends SerializationFormat> format() default SerializationFormat.Unspecified.class;

    /**
     * The serialization format used for the event.
     *
     * @return The serialization format used for the event.
     * @deprecated use {@link #format()}; the constants map to {@code JsonFormat} and {@code AvroFormat}
     */
    @Deprecated
    Serialization serialization() default Serialization.JSON;

    /**
     * The semantic version of the event contract. Producers stamp it in the {@code prefab-event-version} header.
     * PATCH: no contract change. MINOR: backward-compatible change, no migration. MAJOR: breaking change, a
     * {@link EventMigration} is required.
     *
     * @return the version, {@code major.minor.patch}
     */
    String version() default "1.0.0";

    /**
     * The compatibility mode the annotation processor enforces against the committed baseline contract.
     *
     * @return the compatibility mode
     */
    Compatibility compatibility() default Compatibility.DEFAULT;

    /**
     * The oldest version that is still supported. Messages of an older major version are rejected explicitly.
     * Empty means that every version for which a migration chain exists is supported.
     *
     * @return the minimum supported version, empty if not restricted
     */
    String minSupportedVersion() default "";

    /**
     * Whether Prefab should generate an event serialization conformance test for this event.
     *
     * @return {@code false} to opt out of this event's generated serialization test
     */
    boolean conformanceTest() default true;

    /** The supported messaging platforms. */
    enum Platform {
        /**
         * Derive the platform from the from application configuration. The platform can only be derived if there is a
         * single messaging platform configured. If not, an error will be raised during code generation.
         */
        DERIVED,
        /** Kafka messaging platform. */
        KAFKA {
            @Override
            public String toString() {
                return "Kafka";
            }
        },
        /** Pub/Sub messaging platform. */
        PUB_SUB {
            @Override
            public String toString() {
                return "Pub/Sub";
            }
        },
        /** AWS SNS/SQS messaging platform. */
        SNS_SQS {
            @Override
            public String toString() {
                return "SNS/SQS";
            }
        },
    }

    /**
     * The built-in serialization formats.
     *
     * @deprecated use {@link Event#format()}
     */
    @Deprecated
    enum Serialization {
        /** JSON serialization format. */
        JSON,

        /** AVRO serialization format. */
        AVRO
    }
}
