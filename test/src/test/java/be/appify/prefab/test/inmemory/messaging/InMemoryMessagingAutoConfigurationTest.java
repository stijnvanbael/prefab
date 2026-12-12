package be.appify.prefab.test.inmemory.messaging;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.avro.format.SchemaRegistrySupport;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.domain.DomainEventDispatcher;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.domain.TypedEvent;
import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.core.messaging.EventRegistry;
import be.appify.prefab.core.spring.JsonUtil;
import be.appify.prefab.kafka.DynamicDeserializer;
import be.appify.prefab.kafka.DynamicSerializer;
import be.appify.prefab.test.inmemory.InMemoryTransactionManager;
import io.confluent.kafka.streams.serdes.avro.GenericAvroSerde;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.kafka.autoconfigure.KafkaConfigBuilder;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Headers;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

public class InMemoryMessagingAutoConfigurationTest {

    @Event(topic = "users")
    public record UserCreated(String id) {
    }

    @Event(topic = "deleted-users")
    public record UserDeleted(String id) {
    }

    @Event(topic = "customers", typeArguments = Customer.class)
    public record Changed<T>(String id, T payload) {
    }

    public record Customer(String name) {
    }

    private static final EventType<Changed<Customer>> CUSTOMERS = new EventType<>() {
    };

    /** Mirrors a generated {@code {Aggregate}KafkaConsumer}. */
    public static class UserConsumer {
        final List<String> received = new ArrayList<>();

        @KafkaListener(topics = "${topics.users}", groupId = "${spring.application.name:app}.created")
        public void onUserCreated(UserCreated event) {
            received.add("created:" + event.id());
        }

        @KafkaListener(topics = "#{'${topics.deleted}'.toLowerCase()}", groupId = "deleted")
        public void onUserDeleted(UserDeleted event) {
            received.add("deleted:" + event.id());
        }

        @KafkaListener(topics = {"users", "${topics.users}"}, groupId = "audit")
        public void audit(UserCreated event) {
            received.add("audit:" + event.id());
        }

        @KafkaListener(topics = "customers", groupId = "customers")
        public void onCustomerChanged(Changed<Customer> event, @Header(EventType.HEADER) String eventType) {
            received.add("customer:" + event.payload().name() + ":" + eventType);
        }
    }

    /** Mirrors an observed generated consumer, which reads the delivered topic from the Kafka header. */
    public static class ObservedConsumer {
        final List<String> received = new ArrayList<>();

        @KafkaListener(topics = "deleted-users", groupId = "observed")
        public void onUserDeleted(
                UserDeleted event,
                @Headers Map<String, Object> headers,
                @Header(KafkaHeaders.RECEIVED_TOPIC) String topic
        ) {
            received.add("observed:" + event.id() + ":" + topic + ":" + headers.get(KafkaHeaders.RECEIVED_TOPIC));
        }
    }

    /** Mirrors a generated consumer: transactional, and publishing a follow-up event. */
    public static class TransactionalConsumer {
        private final DomainEventDispatcher dispatcher;

        public TransactionalConsumer(DomainEventDispatcher dispatcher) {
            this.dispatcher = dispatcher;
        }

        @Transactional
        @KafkaListener(topics = "users", groupId = "transactional")
        public void onUserCreated(UserCreated event) {
            dispatcher.dispatch(new UserDeleted(event.id()));
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class TransactionConfiguration {
        @Bean
        InMemoryTransactionManager transactionManager() {
            return new InMemoryTransactionManager();
        }
    }

    public static class FailingConsumer {
        @KafkaListener(topics = "users", groupId = "failing")
        public void onUserCreated(UserCreated event) {
            throw new IllegalStateException("cannot handle " + event.id());
        }
    }

    private static EventRegistry registry() {
        var registry = new EventRegistry();
        registry.register("users", UserCreated.class, JsonFormat.class);
        registry.register("deleted-users", UserDeleted.class, JsonFormat.class);
        registry.register("customers", CUSTOMERS, JsonFormat.class);
        return registry;
    }

    private final ApplicationContextRunner runner = runnerWith(InMemoryMessagingAutoConfigurationTest::registry);

    private static ApplicationContextRunner runnerWith(Supplier<EventRegistry> registry) {
        return runnerWith(
                registry, () -> SerializationFormats.of(
                        new JsonFormat(), new AvroFormat(new DefaultConversionService(), registry.get())));
    }

    private static ApplicationContextRunner runnerWith(
            Supplier<EventRegistry> registry,
            Supplier<SerializationFormats> formats
    ) {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        InMemoryMessagingAutoConfiguration.class, TestMessageCodecAutoConfiguration.class))
                .withBean(EventRegistry.class, registry)
                .withBean(ConversionService.class, DefaultConversionService::new)
                .withBean(SerializationFormats.class, formats)
                .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
                .withBean(JsonUtil.class, () -> new JsonUtil(JsonMapper.builder().build()))
                .withPropertyValues("prefab.test.containers=false", "topics.users=users",
                        "topics.deleted=DELETED-USERS");
    }

    @Test
    void registersTheBusAsDispatcherInMemoryMode() {
        runner.withBean(UserConsumer.class).run(context -> {
            assertThat(context).hasSingleBean(InMemoryEventBus.class);
            var dispatcher = context.getBean(DomainEventDispatcher.class);
            assertThat(dispatcher.canDispatch(UserCreated.class)).isTrue();
            assertThat(dispatcher.canDispatch(CUSTOMERS)).isTrue();
            dispatcher.dispatch(new UserCreated("1"));
            assertThat(context.getBean(UserConsumer.class).received).contains("created:1", "audit:1");
        });
    }

    @Test
    void suppliesTheDeliveredTopicLikeAKafkaBroker() {
        runner.withBean(ObservedConsumer.class).run(context -> {
            context.getBean(DomainEventDispatcher.class).dispatch(new UserDeleted("7"));

            assertThat(context.getBean(ObservedConsumer.class).received)
                    .contains("observed:7:deleted-users:deleted-users");
        });
    }

    @Test
    void replacesAConfiguredSchemaRegistryUrlByTheMockRegistry() {
        runner.withPropertyValues(
                        "spring.kafka.properties.schema.registry.url=http://localhost:8081",
                        "spring.kafka.producer.properties.schema.registry.url=http://localhost:8081",
                        "spring.kafka.consumer.properties.schema.registry.url=http://localhost:8081",
                        "spring.kafka.streams.properties.schema.registry.url=http://localhost:8081",
                        "spring.kafka.streams.properties.prefab.mock-schema-registry.enabled=false",
                        "spring.kafka.streams.properties.normalize.schemas=true")
                .run(context -> {
                    var kafka = context.getBean(KafkaProperties.class);

                    assertThat(context).hasSingleBean(DynamicSerializer.class);
                    for (var properties : List.of(
                            kafka.getProperties(), kafka.getProducer().getProperties(),
                            kafka.getConsumer().getProperties(), kafka.getStreams().getProperties())) {
                        assertThat(properties).containsEntry("schema.registry.url", "mock://schema-url")
                                .containsEntry("prefab.mock-schema-registry.enabled", "true");
                    }
                    assertThat(kafka.getStreams().getProperties()).containsEntry("normalize.schemas", "true");
                });
    }

    @Test
    void registersNothingInContainersMode() {
        runner.withPropertyValues("prefab.test.containers=true")
                .run(context -> assertThat(context).doesNotHaveBean(InMemoryEventBus.class));
    }

    @Test
    void doesNotChangeRegistrySettingsOutsideInMemoryMode() {
        var kafka = new KafkaProperties();
        kafka.getProperties().put("schema.registry.url", "https://common.example");
        kafka.getStreams().getProperties().put("schema.registry.url", "https://streams.example");
        runner.withBean(KafkaProperties.class, () -> kafka)
                .withPropertyValues("prefab.test.containers=true")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(InMemoryEventBus.class);
                    assertThat(kafka.getProperties()).containsExactlyEntriesOf(
                            Map.of("schema.registry.url", "https://common.example"));
                    assertThat(kafka.getStreams().getProperties()).containsExactlyEntriesOf(
                            Map.of("schema.registry.url", "https://streams.example"));
                });
    }

    @Test
    void invokesEachListenerMethodOncePerMessageWithResolvedTopics() {
        runner.withBean(UserConsumer.class).run(context -> {
            var bus = context.getBean(InMemoryEventBus.class);

            bus.dispatch(new UserCreated("1"));
            bus.dispatch(new UserDeleted("2"));

            assertThat(context.getBean(UserConsumer.class).received)
                    .containsExactlyInAnyOrder("created:1", "audit:1", "deleted:2");
        });
    }

    @Test
    void deliversEventsPublishedByTransactionalListeners() {
        runner.withUserConfiguration(TransactionConfiguration.class)
                .withBean(TransactionalConsumer.class)
                .withBean(UserConsumer.class)
                .run(context -> {
                    var bus = context.getBean(InMemoryEventBus.class);
                    var transaction = new TransactionTemplate(context.getBean(InMemoryTransactionManager.class));

                    transaction.executeWithoutResult(status -> bus.dispatch(new UserCreated("1")));

                    assertThat(context.getBean(UserConsumer.class).received).contains("deleted:1");
                    assertThat(bus.failures()).isEmpty();
                });
    }

    @Test
    void passesTheEventTypeHeaderOfGenericBindings() {
        runner.withBean(UserConsumer.class).run(context -> {
            var bus = context.getBean(InMemoryEventBus.class);

            bus.dispatch(new TypedEvent<>(CUSTOMERS, new Changed<>("1", new Customer("Ada"))));

            assertThat(context.getBean(UserConsumer.class).received)
                    .containsExactly("customer:Ada:" + CUSTOMERS.id());
        });
    }

    @Test
    void recordsListenerFailuresWithoutFailingThePublisher() {
        runner.withBean(FailingConsumer.class).run(context -> {
            var bus = context.getBean(InMemoryEventBus.class);

            bus.dispatch(new UserCreated("1"));

            assertThat(bus.failures()).singleElement().satisfies(failure -> {
                assertThat(failure.topic()).isEqualTo("users");
                assertThat(failure.subscriber()).endsWith(".onUserCreated");
                assertThat(failure.cause()).hasMessage("cannot handle 1");
            });
        });
    }

    @Test
    void startsWithAvroTopicsWithoutSchemaRegistryUrl() {
        runnerWith(() -> {
            var registry = new EventRegistry();
            registry.register("users", UserCreated.class, AvroFormat.class);
            return registry;
        }).run(context -> assertThat(context).hasNotFailed().hasSingleBean(InMemoryEventBus.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:8081", "mock://mocked", ""})
    void externalSerdeCreatedBeforePrefabUsesTheSameRegistryInBothDirections(String url) {
        Supplier<EventRegistry> avroRegistry = () -> {
            var registry = new EventRegistry();
            registry.register("users", UserCreated.class, AvroFormat.class);
            return registry;
        };
        runnerWith(
                avroRegistry, () -> {
                    var conversion = new DefaultConversionService();
                    conversion.addConverter(
                            GenericRecord.class, UserCreated.class,
                            record -> new UserCreated(record.get("id").toString()));
                    return SerializationFormats.of(new JsonFormat(), new AvroFormat(conversion, avroRegistry.get()));
                }).withUserConfiguration(SerdeBeforePrefabConfiguration.class)
                .withPropertyValues(
                        "spring.kafka.properties.schema.registry.url=" + url,
                        "spring.kafka.streams.properties.schema.registry.url=" + url,
                        "spring.kafka.streams.properties.prefab.mock-schema-registry.enabled=false",
                        "spring.kafka.streams.properties.normalize.schemas=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var kafka = context.getBean(KafkaProperties.class);
                    var commonBefore = Map.copyOf(kafka.getProperties());
                    var streamsBefore = Map.copyOf(kafka.getStreams().getProperties());
                    var settings = SchemaRegistrySupport.resolve(
                            kafka.getProperties(), KafkaConfigBuilder.of(kafka).streams().build());
                    assertThat(settings).containsEntry("schema.registry.url", "mock://schema-url")
                            .containsEntry("normalize.schemas", "true");
                    assertThat(kafka.getProperties()).containsExactlyInAnyOrderEntriesOf(commonBefore);
                    assertThat(kafka.getStreams().getProperties()).containsExactlyInAnyOrderEntriesOf(streamsBefore);

                    var serde = context.getBean(GenericAvroSerde.class);
                    var record = new GenericData.Record(new Schema.Parser().parse("""
                            {"type":"record","name":"InMemoryMessagingAutoConfigurationTest_UserCreated",
                             "fields":[{"name":"id","type":"string"}]}
                            """));
                    record.put("id", "external");
                    var serializer = context.getBean(DynamicSerializer.class);
                    var deserializer = context.getBean(DynamicDeserializer.class);

                    var fromExternal = serde.serializer().serialize("users", record);
                    var fromPrefab = serializer.serialize("users", record);
                    assertThat(serde.deserializer().deserialize("users", fromPrefab).get("id").toString())
                            .isEqualTo("external");
                    assertThat(deserializer.deserialize("users", fromExternal)).isEqualTo(new UserCreated("external"));
                    assertThat(fromPrefab).isEqualTo(fromExternal);
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class SerdeBeforePrefabConfiguration {
        @Bean
        GenericAvroSerde externalSerde(KafkaProperties kafka) {
            var serde = new GenericAvroSerde();
            serde.configure(SchemaRegistrySupport.resolve(
                    kafka.getProperties(), KafkaConfigBuilder.of(kafka).streams().build()), false);
            return serde;
        }

        @Bean
        @DependsOn("externalSerde")
        DynamicSerializer dynamicSerializer(KafkaProperties kafka, SerializationFormats formats, EventRegistry registry) {
            return new DynamicSerializer(kafka, formats, registry);
        }
    }
}
