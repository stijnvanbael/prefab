package com.example.streams;

import be.appify.prefab.avro.format.SchemaRegistrySupport;
import io.confluent.kafka.streams.serdes.avro.GenericAvroSerde;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;

public final class ExternalAvroSerdeFactory {
    private ExternalAvroSerdeFactory() {
    }

    public static GenericAvroSerde create(KafkaProperties properties) {
        var settings = SchemaRegistrySupport.resolve(properties.getProperties(), properties.buildStreamsProperties());
        var serde = new GenericAvroSerde();
        serde.configure(settings, false);
        return serde;
    }
}
