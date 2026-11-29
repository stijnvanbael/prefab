package be.appify.prefab.test.inmemory.messaging.formatspike;

import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.kafka.EventRegistry;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.core.versioning.EventVersions;
import be.appify.prefab.core.versioning.MessageVersions;
import be.appify.prefab.test.inmemory.messaging.EncodedMessage;
import be.appify.prefab.test.inmemory.messaging.MessageCodec;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import tools.jackson.databind.json.JsonMapper;

/**
 * A transport stand-in for the TASK-407 spike. It does what decision-015 asks of every transport: keep type identity
 * and version headers, stamp {@code prefab-content-type}, pass format metadata through, and leave the payload to the
 * format of the topic. Migrations run on {@link SerializationFormat#decodeTree}.
 */
final class FormatMessageCodec implements MessageCodec {
    static final String CONTENT_TYPE_HEADER = "prefab-content-type";
    static final String TYPE_HEADER = "type";

    private final EventRegistry registry;
    private final Map<String, SerializationFormat> formatsByTopic;
    private final EventMigrator migrator;
    private final JsonMapper mapper;

    FormatMessageCodec(EventRegistry registry, Map<String, SerializationFormat> formatsByTopic,
            EventMigrator migrator) {
        this.registry = registry;
        this.formatsByTopic = Map.copyOf(formatsByTopic);
        this.migrator = migrator;
        this.mapper = JsonMapper.builder().build();
    }

    @Override
    public boolean supports(Class<?> eventType) {
        return registry.topicsForType(eventType).stream().anyMatch(formatsByTopic::containsKey);
    }

    @Override
    public boolean supports(EventType<?> eventType) {
        return false;
    }

    @Override
    public EncodedMessage encode(String topic, Object event) {
        var encoded = formatFor(topic).encode(topic, event);
        var headers = new HashMap<>(encoded.metadata());
        headers.putAll(EventVersions.headersFor(event));
        headers.put(TYPE_HEADER, event.getClass().getName());
        headers.put(CONTENT_TYPE_HEADER, formatFor(topic).contentType());
        return new EncodedMessage(topic, headers, encoded.payload(), this);
    }

    @Override
    public Object decode(EncodedMessage message) {
        var format = formatFor(message.topic());
        var contentType = message.header(CONTENT_TYPE_HEADER).orElse(format.contentType());
        if (!contentType.equals(format.contentType())) {
            throw new IllegalArgumentException("Topic " + message.topic() + " expects " + format.contentType()
                    + " but the message is " + contentType);
        }
        var typeHint = message.header(TYPE_HEADER);
        var context = new SerializationFormat.DecodeContext(message.topic(), message.payload(), message.headers(),
                typeHint, targetType(message.topic(), typeHint));
        var plan = migrator.plan(context.target(), MessageVersions.from(message.headers()::get));
        return plan.isRequired() ? plan.apply(format.decodeTree(context), mapper) : format.decode(context);
    }

    private Class<?> targetType(String topic, Optional<String> typeHint) {
        var topicType = registry.typeFor(topic);
        return typeHint.flatMap(registry::typeByClassName).filter(topicType::isAssignableFrom).orElse(topicType);
    }

    private SerializationFormat formatFor(String topic) {
        var format = formatsByTopic.get(topic);
        if (format == null) {
            throw new IllegalArgumentException("No serialization format registered for topic " + topic);
        }
        return format;
    }
}
