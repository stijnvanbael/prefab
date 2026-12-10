package be.appify.prefab.streams.kafka;

import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.streams.Topology;
import org.apache.kafka.streams.TopologyDescription;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.config.KafkaStreamsInfrastructureCustomizer;
import org.springframework.kafka.core.KafkaAdmin;

/**
 * Creates the registered source topics of a streams topology right before Kafka Streams starts.
 *
 * <p>Kafka Streams does not create its source topics. Starting it on a broker where a source topic does not exist yet
 * makes the partition assignor log a {@code MissingSourceTopicException}, rebalance and retry until the topic appears.
 * Spring Kafka builds the topology and calls {@link #configureTopology(Topology)} before it creates and starts the
 * {@code KafkaStreams} instance, so provisioning here makes the order deterministic.
 *
 * <p>Only topics that are registered as event topics are created. Internal repartition topics also show up as source
 * topics but are owned by Kafka Streams, which creates them with the partition count it needs.
 */
final class SourceTopicProvisioner implements KafkaStreamsInfrastructureCustomizer {
    private static final Logger log = LoggerFactory.getLogger(SourceTopicProvisioner.class);

    private final KafkaAdmin admin;
    private final Predicate<String> registeredTopic;

    SourceTopicProvisioner(KafkaAdmin admin, Predicate<String> registeredTopic) {
        this.admin = admin;
        this.registeredTopic = registeredTopic;
    }

    @Override
    public void configureTopology(Topology topology) {
        var topics = sourceTopics(topology).stream().filter(registeredTopic).toList();
        if (!topics.isEmpty()) {
            log.info("Provisioning {} streams source topics before the streams start", topics.size());
            admin.createOrModifyTopics(topics.stream()
                    .map(topic -> new NewTopic(topic, Optional.empty(), Optional.empty()))
                    .toArray(NewTopic[]::new));
        }
    }

    private static Set<String> sourceTopics(Topology topology) {
        var topics = new TreeSet<String>();
        for (var subtopology : topology.describe().subtopologies()) {
            for (var node : subtopology.nodes()) {
                if (node instanceof TopologyDescription.Source source && source.topicSet() != null) {
                    topics.addAll(source.topicSet());
                }
            }
        }
        for (var globalStore : topology.describe().globalStores()) {
            topics.addAll(globalStore.source().topicSet());
        }
        return topics;
    }
}
