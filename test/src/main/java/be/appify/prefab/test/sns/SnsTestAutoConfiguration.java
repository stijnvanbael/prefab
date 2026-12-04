package be.appify.prefab.test.sns;

import be.appify.prefab.core.sns.SnsConfiguration;
import be.appify.prefab.core.sns.SqsUtil;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import be.appify.prefab.test.SharedTestContainers;
import be.appify.prefab.test.TestContainerNameResolver;
import io.awspring.cloud.sns.core.SnsTemplate;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.PropertyResolver;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.utility.DockerImageName;

import static org.testcontainers.containers.localstack.LocalStackContainer.Service.SNS;
import static org.testcontainers.containers.localstack.LocalStackContainer.Service.SQS;

/**
 * Autoconfiguration for SNS/SQS tests using LocalStack.
 */
@AutoConfiguration(after = SnsConfiguration.class)
@ConditionalOnClass({SnsTemplate.class, SqsUtil.class})
@ConditionalOnBean(PrefabCoreConfiguration.class)
@Import({SnsTestCleaner.class, SnsTestLifecycle.class})
public class SnsTestAutoConfiguration {
    private static final String LOCALSTACK_IMAGE = "localstack/localstack:4";

    /**
     * Constructs a new SnsTestAutoConfiguration.
     */
    public SnsTestAutoConfiguration() {
    }

    @Bean(destroyMethod = "")
    @ConditionalOnMissingBean(name = "localStackContainer")
    LocalStackContainer localStackContainer(PropertyResolver propertyResolver) {
        var containerName = TestContainerNameResolver.resolveSharedContainerName(
                propertyResolver, "localstack", "prefab.test.localstack.container-name");
        return SharedTestContainers.getOrStart(containerName, LOCALSTACK_IMAGE, () -> new LocalStackContainer(
                DockerImageName.parse(LOCALSTACK_IMAGE))
                .withServices(SNS, SQS)
                .withReuse(true)
                .withCreateContainerCmdModifier(cmd -> cmd.withName(containerName)));
    }

    @Bean
    DynamicPropertyRegistrar snsPropertiesRegistrar(LocalStackContainer localStackContainer) {
        return registry -> {
            registry.add("spring.cloud.aws.region.static", localStackContainer::getRegion);
            registry.add("spring.cloud.aws.credentials.access-key", localStackContainer::getAccessKey);
            registry.add("spring.cloud.aws.credentials.secret-key", localStackContainer::getSecretKey);
            registry.add("spring.cloud.aws.sns.endpoint",
                    () -> localStackContainer.getEndpointOverride(SNS).toString());
            registry.add("spring.cloud.aws.sqs.endpoint",
                    () -> localStackContainer.getEndpointOverride(SQS).toString());
        };
    }
}
