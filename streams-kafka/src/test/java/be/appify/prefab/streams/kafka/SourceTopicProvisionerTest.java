package be.appify.prefab.streams.kafka;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.StreamsConfig;
import org.apache.kafka.streams.kstream.Consumed;
import org.apache.kafka.streams.kstream.Grouped;
import org.apache.kafka.streams.kstream.Produced;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaAdmin;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class SourceTopicProvisionerTest {
    private final KafkaAdmin admin = mock(KafkaAdmin.class);

    @Test
    void createsRegisteredSourceTopicsBeforeStreamsStart() {
        var builder = new StreamsBuilder();
        builder.stream("orders", Consumed.with(Serdes.String(), Serdes.String()))
                .to("shipments", Produced.with(Serdes.String(), Serdes.String()));
        builder.stream("payments", Consumed.with(Serdes.String(), Serdes.String()));

        new SourceTopicProvisioner(admin, Set.of("orders", "payments", "shipments")::contains)
                .configureTopology(builder.build());

        assertThat(createdTopics()).containsExactly("orders", "payments");
    }

    @Test
    void leavesTopicsThatAreNotRegisteredEventTopicsToKafkaStreams() {
        var builder = new StreamsBuilder();
        builder.stream("orders", Consumed.with(Serdes.String(), Serdes.String()))
                .groupBy((key, value) -> value, Grouped.with(Serdes.String(), Serdes.String()))
                .count();
        var properties = new Properties();
        properties.put(StreamsConfig.APPLICATION_ID_CONFIG, "test");
        properties.put(StreamsConfig.BOOTSTRAP_SERVERS_CONFIG, "dummy:9092");
        var topology = builder.build(properties);

        new SourceTopicProvisioner(admin, Set.of("orders")::contains).configureTopology(topology);

        assertThat(createdTopics()).containsExactly("orders");
    }

    @Test
    void createsTheSourceTopicOfGlobalStores() {
        var builder = new StreamsBuilder();
        builder.globalTable("catalog", Consumed.with(Serdes.String(), Serdes.String()));

        new SourceTopicProvisioner(admin, Set.of("catalog")::contains).configureTopology(builder.build());

        assertThat(createdTopics()).containsExactly("catalog");
    }

    @Test
    void doesNothingWithoutRegisteredSourceTopics() {
        var builder = new StreamsBuilder();
        builder.stream("internal", Consumed.with(Serdes.String(), Serdes.String()));

        new SourceTopicProvisioner(admin, topic -> false).configureTopology(builder.build());

        verify(admin, never()).createOrModifyTopics(any(NewTopic[].class));
    }

    private List<String> createdTopics() {
        var topics = ArgumentCaptor.forClass(NewTopic[].class);
        verify(admin).createOrModifyTopics(topics.capture());
        return Arrays.stream(topics.getValue()).map(NewTopic::name).toList();
    }
}
