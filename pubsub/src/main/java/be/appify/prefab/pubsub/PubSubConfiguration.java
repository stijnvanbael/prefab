package be.appify.prefab.pubsub;

import be.appify.prefab.core.format.FormatConfiguration;
import be.appify.prefab.core.messaging.PrefabRegistryConfiguration;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import com.google.cloud.spring.pubsub.PubSubAdmin;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Import;

/**
 * Auto-configuration of the Pub/Sub runtime: the publisher, the serializers and the topic and subscription support.
 */
@AutoConfiguration(after = PrefabRegistryConfiguration.class)
@Import({PubSubUtil.class, FormatConfiguration.class, PubSubSerializer.class, PubSubDeserializer.class, GenericPubSubPublisher.class})
@ConditionalOnClass(PubSubAdmin.class)
@ConditionalOnBean(PrefabCoreConfiguration.class)
public class PubSubConfiguration {

    /** Constructs a new PubSubConfiguration. */
    public PubSubConfiguration() {
    }
}
