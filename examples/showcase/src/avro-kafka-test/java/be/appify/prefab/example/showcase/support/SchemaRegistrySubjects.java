package be.appify.prefab.example.showcase.support;

import be.appify.prefab.avro.format.SchemaRegistrySupport;
import io.confluent.kafka.schemaregistry.avro.AvroSchemaProvider;
import io.confluent.kafka.schemaregistry.client.SchemaRegistryClientFactory;
import java.util.List;
import java.util.Map;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;

/**
 * Lists subjects from the schema registry used by a showcase test.
 *
 * <p>In-memory tests use Confluent's shared mock scope, while container tests expose the registry over HTTP.
 */
public final class SchemaRegistrySubjects {

    private static final int CLIENT_CACHE_CAPACITY = 100;

    private SchemaRegistrySubjects() {
    }

    /**
     * Lists subjects from the active producer schema registry.
     *
     * @param kafkaProperties the active Kafka properties
     * @return the registered schema subjects
     * @throws Exception when the registry cannot be queried
     */
    public static List<String> list(KafkaProperties kafkaProperties) throws Exception {
        var settings = SchemaRegistrySupport.resolve(kafkaProperties.getProperties(),
                kafkaProperties.getProducer().getProperties());
        var url = settings.get(SchemaRegistrySupport.SCHEMA_REGISTRY_URL).toString();
        try (var client = SchemaRegistryClientFactory.newClient(url, CLIENT_CACHE_CAPACITY,
                List.of(new AvroSchemaProvider()), settings, Map.of())) {
            return List.copyOf(client.getAllSubjects());
        }
    }
}
