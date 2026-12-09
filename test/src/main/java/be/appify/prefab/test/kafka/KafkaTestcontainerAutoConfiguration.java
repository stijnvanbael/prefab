package be.appify.prefab.test.kafka;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import be.appify.prefab.test.SharedTestContainers;
import be.appify.prefab.test.TestContainerNameResolver;
import be.appify.prefab.test.inmemory.TestInfrastructureMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.PropertyResolver;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.kafka.KafkaContainer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;

@AutoConfiguration(before = KafkaTestAutoConfiguration.class)
@ConditionalOnClass(KafkaTemplate.class)
@ConditionalOnBean(PrefabCoreConfiguration.class)
@ConditionalOnProperty(name = TestInfrastructureMode.PROPERTY, havingValue = "true")
public class KafkaTestcontainerAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(KafkaTestcontainerAutoConfiguration.class);
    private static final String KAFKA_IMAGE = "apache/kafka:4.4.0";
    private static final String SCHEMA_REGISTRY_IMAGE = "confluentinc/cp-schema-registry:8.4.0";

    @Bean
    @ConditionalOnMissingBean(name = "kafkaNetwork")
    Network kafkaNetwork(PropertyResolver propertyResolver) {
        return new ReusableNetwork(kafkaNetworkName(propertyResolver));
    }

    static String kafkaNetworkName(PropertyResolver propertyResolver) {
        return TestContainerNameResolver.resolveSharedContainerName(
                propertyResolver, "kafka", "prefab.test.kafka.network-name");
    }

    @Bean(destroyMethod = "")
    @ServiceConnection
    @ConditionalOnMissingBean(name = "kafkaContainer")
    KafkaContainer kafkaContainer(Network kafkaNetwork, PropertyResolver propertyResolver) {
        var containerName = TestContainerNameResolver.resolveSharedContainerName(
                propertyResolver, "kafka", "prefab.test.kafka.container-name");
        return SharedTestContainers.getOrStart(containerName, KAFKA_IMAGE, () -> new KafkaContainer(KAFKA_IMAGE)
                .withNetwork(kafkaNetwork)
                .withNetworkAliases("kafka")
                .withListener("0.0.0.0:9095", () -> "kafka:9095")
                .withReuse(true)
                .withCreateContainerCmdModifier(cmd -> cmd.withName(containerName)));
    }

    @Bean(destroyMethod = "")
    @ConditionalOnMissingBean(name = "kafkaSchemaRegistryContainer")
    @ConditionalOnProperty(name = "prefab.test.schema-registry.enabled", havingValue = "true")
    GenericContainer<?> kafkaSchemaRegistryContainer(
            GenericContainer<?> kafkaContainer, Network kafkaNetwork, PropertyResolver propertyResolver) {
        var containerName = TestContainerNameResolver.resolveSharedContainerName(
                propertyResolver, "schema-registry", "prefab.test.schema-registry.container-name");
        return SharedTestContainers.getOrStart(containerName, SCHEMA_REGISTRY_IMAGE, () -> new GenericContainer<>(SCHEMA_REGISTRY_IMAGE)
                .withExposedPorts(8081)
                .withNetwork(kafkaNetwork)
                .dependsOn(kafkaContainer)
                .withEnv("SCHEMA_REGISTRY_KAFKASTORE_BOOTSTRAP_SERVERS", "PLAINTEXT://kafka:9095")
                .withEnv("SCHEMA_REGISTRY_HOST_NAME", "schema-registry")
                .withEnv("SCHEMA_REGISTRY_LISTENERS", "http://0.0.0.0:8081")
                .waitingFor(Wait.forHttp("/subjects").forStatusCode(200))
                .withReuse(true)
                .withCreateContainerCmdModifier(cmd -> cmd.withName(containerName)));
    }

    @Bean
    @ConditionalOnBean(name = "kafkaSchemaRegistryContainer")
    DynamicPropertyRegistrar kafkaSchemaRegistryPropertiesRegistrar(GenericContainer<?> kafkaSchemaRegistryContainer) {
        return registry -> {
            var schemaRegistryUrl = "http://%s:%d".formatted(
                    kafkaSchemaRegistryContainer.getHost(), kafkaSchemaRegistryContainer.getMappedPort(8081));
            registry.add("spring.kafka.consumer.properties.schema.registry.url", () -> schemaRegistryUrl);
            registry.add("spring.kafka.producer.properties.schema.registry.url", () -> schemaRegistryUrl);
            registry.add("spring.kafka.streams.properties.schema.registry.url", () -> schemaRegistryUrl);
            resetSchemaRegistryCompatibility(schemaRegistryUrl);
        };
    }

    private void resetSchemaRegistryCompatibility(String schemaRegistryUrl) {
        try {
            var client = HttpClient.newHttpClient();
            var request = HttpRequest.newBuilder()
                    .uri(URI.create(schemaRegistryUrl + "/config"))
                    .header("Content-Type", "application/vnd.schemaregistry.v1+json")
                    .PUT(HttpRequest.BodyPublishers.ofString("{\"compatibility\": \"NONE\"}"))
                    .build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            log.info("Schema Registry global compatibility reset to NONE (status={})", response.statusCode());
        } catch (Exception e) {
            log.warn("Could not reset Schema Registry compatibility — schema incompatibilities may cause test failures", e);
        }
    }

    private static final class ReusableNetwork implements Network {

        private final String name;
        private String id;

        private ReusableNetwork(String name) {
            this.name = name;
        }

        @Override
        public synchronized String getId() {
            if (this.id == null) {
                this.id = findOrCreateNetworkId();
            }
            return this.id;
        }

        private String findOrCreateNetworkId() {
            var dockerClient = DockerClientFactory.instance().client();
            var existingNetworkId = findExistingNetworkId(dockerClient);
            if (existingNetworkId.isPresent()) {
                return existingNetworkId.get();
            }

            try {
                return dockerClient.createNetworkCmd()
                        .withName(this.name)
                        .withCheckDuplicate(true)
                        .exec()
                        .getId();
            } catch (RuntimeException exception) {
                return findExistingNetworkId(dockerClient)
                        .orElseThrow(() -> new IllegalStateException(
                                "Unable to create or locate Kafka test network '" + this.name + "'", exception));
            }
        }

        private Optional<String> findExistingNetworkId(com.github.dockerjava.api.DockerClient dockerClient) {
            return dockerClient.listNetworksCmd()
                    .withNameFilter(this.name)
                    .exec()
                    .stream()
                    .map(com.github.dockerjava.api.model.Network::getId)
                    .findFirst();
        }

        @Override
        public void close() {
        }
    }
}
