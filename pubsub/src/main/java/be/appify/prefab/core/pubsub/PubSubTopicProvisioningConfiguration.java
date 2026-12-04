package be.appify.prefab.core.pubsub;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.PrefabRegistryConfiguration;
import be.appify.prefab.core.messaging.TopicProvisioning;
import com.google.cloud.spring.pubsub.PubSubAdmin;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

/** Provisions the Pub/Sub topics of concrete event bindings, including bindings without handlers or publications. */
@AutoConfiguration(after = {PrefabRegistryConfiguration.class, PubSubConfiguration.class})
@ConditionalOnClass(PubSubAdmin.class)
public class PubSubTopicProvisioningConfiguration {

    /** Constructs a new PubSubTopicProvisioningConfiguration. */
    public PubSubTopicProvisioningConfiguration() {
    }

    @Bean
    @ConditionalOnBean({EventRegistry.class, PubSubUtil.class})
    SmartInitializingSingleton genericPubSubTopics(EventRegistry registry, PubSubUtil util) {
        return TopicProvisioning.of(registry, Event.Platform.PUB_SUB, util::ensureTopicExists);
    }
}
