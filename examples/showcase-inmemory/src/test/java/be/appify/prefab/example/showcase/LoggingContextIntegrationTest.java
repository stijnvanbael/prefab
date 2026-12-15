package be.appify.prefab.example.showcase;

import be.appify.prefab.example.showcase.ordering.OrderClient;
import be.appify.prefab.example.showcase.ordering.application.OrderService;
import be.appify.prefab.example.showcase.ordering.infrastructure.kafka.OrderKafkaConsumer;
import be.appify.prefab.example.showcase.support.Shop;
import be.appify.prefab.test.IntegrationTest;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@TestPropertySource(properties = {"prefab.logging.context.aggregate-id=true", "prefab.test.containers=false"})
class LoggingContextIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired Shop shop;
    @Autowired OrderClient orders;

    private final ListAppender<ILoggingEvent> serviceLog = new ListAppender<>();
    private final ListAppender<ILoggingEvent> consumerLog = new ListAppender<>();
    private Level serviceLevel;
    private Level consumerLevel;

    @BeforeEach
    void captureLogs() {
        serviceLevel = attach(OrderService.class, serviceLog);
        consumerLevel = attach(OrderKafkaConsumer.class, consumerLog);
    }

    @AfterEach
    void releaseLogs() {
        detach(OrderService.class, serviceLog, serviceLevel);
        detach(OrderKafkaConsumer.class, consumerLog, consumerLevel);
    }

    @Test
    void logLinesOfAGeneratedOperationCarryTheAggregateOperationAndId() throws Exception {
        var order = orders.createOrder(shop.registerCustomer(), shop.stockedProduct(10).id(), 1, BigDecimal.TEN);
        serviceLog.list.clear();

        orders.getOrderById(order);

        assertThat(serviceLog.list).anySatisfy(event -> assertThat(event.getMDCPropertyMap())
                .containsEntry("prefab.aggregate", "Order")
                .containsEntry("prefab.operation", "getById")
                .containsEntry("prefab.aggregateId", order));
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    @Test
    void logLinesOfAGeneratedConsumerCarryTheAggregateEventTypeAndTopic() throws Exception {
        var customer = shop.registerCustomer();
        orders.createOrder(customer, shop.stockedProduct(10).id(), 1, BigDecimal.TEN);
        consumerLog.list.clear();

        mvc.perform(post("/customers/{id}/deactivation", customer).with(user("customer")).with(csrf()))
                .andExpect(status().isOk());

        assertThat(consumerLog.list).anySatisfy(event -> assertThat(event.getMDCPropertyMap())
                .containsEntry("prefab.aggregate", "Order")
                .containsEntry("prefab.event", "be.appify.prefab.example.showcase.customer.CustomerDeactivated")
                .containsEntry("prefab.topic", "showcase.customer-deactivated"));
    }

    private static Level attach(Class<?> type, ListAppender<ILoggingEvent> appender) {
        var logger = (Logger) LoggerFactory.getLogger(type);
        var previous = logger.getLevel();
        logger.setLevel(Level.DEBUG);
        appender.start();
        logger.addAppender(appender);
        return previous;
    }

    private static void detach(Class<?> type, ListAppender<ILoggingEvent> appender, Level level) {
        var logger = (Logger) LoggerFactory.getLogger(type);
        logger.detachAppender(appender);
        logger.setLevel(level);
        appender.stop();
    }
}
