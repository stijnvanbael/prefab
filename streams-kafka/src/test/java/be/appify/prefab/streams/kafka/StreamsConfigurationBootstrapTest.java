package be.appify.prefab.streams.kafka;

import be.appify.prefab.streams.StreamDefinition;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.streams.StreamsConfig;
import org.apache.kafka.streams.Topology;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StreamsConfigurationBootstrapTest {

    @Test
    @SuppressWarnings("deprecation")
    void enablesGlobalProcessingExceptionHandlingUnlessOverridden() {
        KafkaConnectionDetails connection = () -> List.of("dummy:9092");
        var kafkaProperties = new KafkaProperties();
        var configuration = new StreamsConfiguration();
        var key = StreamsConfig.PROCESSING_EXCEPTION_HANDLER_GLOBAL_ENABLED_CONFIG;

        assertThat(configuration.defaultStreamsConfig(connection, "test", null, kafkaProperties)
                .asProperties()).containsEntry(key, "true");

        kafkaProperties.getStreams().getProperties().put(key, "false");

        assertThat(configuration.defaultStreamsConfig(connection, "test", null, kafkaProperties)
                .asProperties()).containsEntry(key, "false");
    }

    @Test
    void streamTopologyBootstrap_shouldBuildAllStreamDefinitions() {
        var builds = new AtomicInteger();
        var topology = new Topology();

        var firstDefinition = new KafkaStreamDefinition(() -> {
            builds.incrementAndGet();
            return topology;
        });
        var secondDefinition = new KafkaStreamDefinition(() -> {
            builds.incrementAndGet();
            return topology;
        });

        var beanFactory = new StaticListableBeanFactory(Map.of(
                "firstDefinition", firstDefinition,
                "secondDefinition", secondDefinition
        ));

        SmartInitializingSingleton bootstrap = new StreamsConfiguration().streamTopologyBootstrap(
                beanFactory.getBeanProvider(StreamDefinition.class)
        );

        bootstrap.afterSingletonsInstantiated();

        assertThat(builds.get()).isEqualTo(2);
        assertThat(firstDefinition.nativeTopology()).isSameAs(topology);
        assertThat(secondDefinition.nativeTopology()).isSameAs(topology);
    }

    @Test
    void resolveProcessingGuarantee_shouldDefaultToAtLeastOnce() {
        assertThat(StreamsConfiguration.resolveProcessingGuarantee(null)).isEqualTo("at_least_once");
        assertThat(StreamsConfiguration.resolveProcessingGuarantee("at_least_once")).isEqualTo("at_least_once");
    }

    @Test
    void resolveProcessingGuarantee_shouldEnableExactlyOnceV2() {
        assertThat(StreamsConfiguration.resolveProcessingGuarantee("exactly_once_v2")).isEqualTo("exactly_once_v2");
        assertThat(StreamsConfiguration.resolveProcessingGuarantee("exactly-once-v2")).isEqualTo("exactly_once_v2");
    }

    @Test
    void resolveProcessingGuarantee_shouldRejectUnsupportedValues() {
        assertThatThrownBy(() -> StreamsConfiguration.resolveProcessingGuarantee("exactly_once"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exactly_once_v2");
    }
}