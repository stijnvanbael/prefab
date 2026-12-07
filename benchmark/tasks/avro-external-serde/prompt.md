A library used by this application configures a Confluent `GenericAvroSerde` independently of Prefab's event
serializers. It must work with Prefab's in-memory tests without requiring an application Schema Registry URL.

Implement `com.example.streams.ExternalAvroSerdeFactory.create(KafkaProperties)` as a public static factory returning
a configured value `GenericAvroSerde`. The caller owns and closes the returned serde.

Use Prefab's supported configuration policy, rather than hard-coding a mock registry URL or interpreting its test flag
in this library. Outside mock mode, Streams-scoped settings take precedence over common settings. Preserve unrelated
serializer options and leave every map in the supplied KafkaProperties unchanged. Mock mode must use the same registry
scope as Prefab, even if Streams properties supply another URL or a false mock flag. Fail clearly when neither a
registry URL nor mock opt-in is configured. Do not start a broker, registry service or containers.
