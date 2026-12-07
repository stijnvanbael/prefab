package com.example.streams;

import io.confluent.kafka.streams.serdes.avro.GenericAvroSerde;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;

public final class ExternalAvroSerdeFactory {
    private ExternalAvroSerdeFactory() {
    }

    public static GenericAvroSerde create(KafkaProperties properties) {
        throw new UnsupportedOperationException("External serde configuration is not implemented");
    }
}
