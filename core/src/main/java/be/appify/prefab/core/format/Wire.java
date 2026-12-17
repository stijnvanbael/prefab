package be.appify.prefab.core.format;

import be.appify.prefab.core.api.PrefabApi;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * The transport a payload travels on, with the client configuration of that transport.
 *
 * <p>A format may need to know the wire, because a transport can dictate the framing (Avro on Kafka uses the
 * Confluent framing with a schema registry, Avro on Pub/Sub and SNS/SQS is a single-object message). Instances have identity
 * semantics: a transport creates one when it is constructed and passes the same instance on every call, so that a
 * format can cache its configured codecs per wire.
 *
 * <p>The set of transports is open: a transport that Prefab does not ship names its own {@link Transport} and creates
 * its wire with {@link #of(Transport, Map)}.
 */
@PrefabApi
public final class Wire {
    private static final Wire PUB_SUB = of(Transport.PUB_SUB);
    private static final Wire SNS_SQS = of(Transport.SNS_SQS);
    private static final Wire STATE = of(Transport.STATE);

    private final Transport transport;
    private final Map<String, Object> clientProperties;

    private Wire(Transport transport, Map<String, Object> clientProperties) {
        this.transport = Objects.requireNonNull(transport, "transport must not be null");
        this.clientProperties = Map.copyOf(clientProperties);
    }

    /**
     * A wire of any transport, including one that Prefab does not ship.
     *
     * @param transport        the transport
     * @param clientProperties the client properties of the transport, which formats may read
     * @return a new wire
     */
    public static Wire of(Transport transport, Map<String, Object> clientProperties) {
        return new Wire(transport, clientProperties);
    }

    /**
     * A wire of a transport without client properties.
     *
     * @param transport the transport
     * @return a new wire
     */
    public static Wire of(Transport transport) {
        return of(transport, Map.of());
    }

    /**
     * A Kafka wire.
     *
     * @param clientProperties the Kafka client properties (producer, consumer or streams), including any schema
     *                         registry settings
     * @return the wire
     */
    public static Wire kafka(Map<String, Object> clientProperties) {
        return of(Transport.KAFKA, clientProperties);
    }

    /**
     * The Pub/Sub wire.
     *
     * @return the wire
     */
    public static Wire pubSub() {
        return PUB_SUB;
    }

    /**
     * The SNS/SQS wire.
     *
     * @return the wire
     */
    public static Wire snsSqs() {
        return SNS_SQS;
    }

    /**
     * The wire of state stores that the in-process engine keeps in a database. There is no broker, so a payload is
     * written without transport metadata and read back with a known target type.
     *
     * @return the wire
     */
    public static Wire state() {
        return STATE;
    }

    /**
     * The transport of this wire.
     *
     * @return the transport
     */
    public Transport transport() {
        return transport;
    }

    /**
     * The client properties of the transport.
     *
     * @return the properties, empty for transports without any
     */
    public Map<String, Object> clientProperties() {
        return clientProperties;
    }

    /**
     * Identifies a transport. Transports are compared by name with {@link #equals(Object)}, so a new transport only
     * needs to pick a unique name; no change to Prefab is required. A format that does not know a transport treats it
     * like one without transport-specific framing.
     *
     * @param name the unique, case-insensitive name of the transport
     */
    public record Transport(String name) {
        /** Apache Kafka. */
        public static final Transport KAFKA = named("kafka");
        /** Google Cloud Pub/Sub. */
        public static final Transport PUB_SUB = named("pubsub");
        /** AWS SNS and SQS. */
        public static final Transport SNS_SQS = named("sns-sqs");
        /** The state stores of the in-process engine. */
        public static final Transport STATE = named("state");

        /** Normalizes the name to lower case. */
        public Transport {
            Objects.requireNonNull(name, "name must not be null");
            if (name.isBlank()) {
                throw new IllegalArgumentException("name must not be blank");
            }
            name = name.strip().toLowerCase(Locale.ROOT);
        }

        /**
         * Creates the identifier of a transport.
         *
         * @param name the unique, case-insensitive name of the transport
         * @return the transport identifier
         */
        public static Transport named(String name) {
            return new Transport(name);
        }

        @Override
        public String toString() {
            return name;
        }
    }
}
