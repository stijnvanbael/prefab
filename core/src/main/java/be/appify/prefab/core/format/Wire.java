package be.appify.prefab.core.format;

import be.appify.prefab.core.api.PrefabApi;
import java.util.Map;

/**
 * The transport a payload travels on, with the client configuration of that transport.
 *
 * <p>A format may need to know the wire, because a transport can dictate the framing (Avro on Kafka uses the
 * Confluent framing with a schema registry, Avro on Pub/Sub and SNS/SQS is bare binary). Instances have identity
 * semantics: a transport creates one when it is constructed and passes the same instance on every call, so that a
 * format can cache its configured codecs per wire.
 */
@PrefabApi
public final class Wire {
    private static final Wire PUB_SUB = new Wire(Transport.PUB_SUB, Map.of());
    private static final Wire SNS_SQS = new Wire(Transport.SNS_SQS, Map.of());
    private static final Wire STATE = new Wire(Transport.STATE, Map.of());

    private final Transport transport;
    private final Map<String, Object> clientProperties;

    private Wire(Transport transport, Map<String, Object> clientProperties) {
        this.transport = transport;
        this.clientProperties = Map.copyOf(clientProperties);
    }

    /**
     * A Kafka wire.
     *
     * @param clientProperties the Kafka client properties (producer, consumer or streams), including any schema
     *                         registry settings
     * @return the wire
     */
    public static Wire kafka(Map<String, Object> clientProperties) {
        return new Wire(Transport.KAFKA, clientProperties);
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

    /** The transports Prefab ships. */
    public enum Transport {
        /** Apache Kafka. */
        KAFKA,
        /** Google Cloud Pub/Sub. */
        PUB_SUB,
        /** AWS SNS and SQS. */
        SNS_SQS,
        /** The state stores of the in-process engine. */
        STATE
    }
}
