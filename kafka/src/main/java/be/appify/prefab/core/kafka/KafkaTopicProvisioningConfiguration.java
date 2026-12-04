package be.appify.prefab.core.kafka;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.PrefabRegistryConfiguration;
import be.appify.prefab.core.messaging.TopicProvisioning;
import java.util.Optional;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaAdmin;

/** Provisions the Kafka topics of concrete event bindings, including bindings without handlers or publications. */
@AutoConfiguration(after = {PrefabRegistryConfiguration.class, KafkaConfiguration.class},
        afterName = "org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration")
@ConditionalOnClass(KafkaAdmin.class)
public class KafkaTopicProvisioningConfiguration {

    /** Constructs a new KafkaTopicProvisioningConfiguration. */
    public KafkaTopicProvisioningConfiguration() {
    }

    @Bean
    @ConditionalOnBean({EventRegistry.class, KafkaAdmin.class})
    SmartInitializingSingleton genericKafkaTopics(EventRegistry registry, KafkaAdmin admin) {
        return TopicProvisioning.of(registry, Event.Platform.KAFKA, topic ->
                admin.createOrModifyTopics(new NewTopic(topic, Optional.empty(), Optional.empty())));
    }
}
