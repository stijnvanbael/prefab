package be.appify.prefab.core.sns;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.messaging.PrefabRegistryConfiguration;
import be.appify.prefab.core.messaging.TopicProvisioning;
import io.awspring.cloud.sns.core.SnsTemplate;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

/** Provisions the SNS topics of concrete event bindings, including bindings without handlers or publications. */
@AutoConfiguration(after = {PrefabRegistryConfiguration.class, SnsConfiguration.class})
@ConditionalOnClass(SnsTemplate.class)
public class SnsTopicProvisioningConfiguration {

    /** Constructs a new SnsTopicProvisioningConfiguration. */
    public SnsTopicProvisioningConfiguration() {
    }

    @Bean
    @ConditionalOnBean({EventRegistry.class, SqsUtil.class})
    SmartInitializingSingleton genericSnsTopics(EventRegistry registry, SqsUtil util) {
        return TopicProvisioning.of(registry, Event.Platform.SNS_SQS, util::ensureTopicExists);
    }
}
