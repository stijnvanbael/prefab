package be.appify.prefab.example.showcase;

import be.appify.prefab.core.domain.MessageLineageHeaders;
import be.appify.prefab.example.showcase.invoicing.InvoiceClient;
import be.appify.prefab.example.showcase.invoicing.InvoiceStatus;
import be.appify.prefab.example.showcase.ordering.OrderClient;
import be.appify.prefab.example.showcase.support.Shop;
import be.appify.prefab.test.IntegrationTest;
import be.appify.prefab.test.inmemory.messaging.EncodedMessage;
import be.appify.prefab.test.inmemory.messaging.InMemoryEventBus;
import java.util.ArrayList;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@TestPropertySource(properties = {"prefab.lineage.enabled=true", "prefab.test.containers=false"})
class MessageLineageIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired InMemoryEventBus bus;
    @Autowired Shop shop;
    @Autowired OrderClient orders;
    @Autowired InvoiceClient invoices;

    @Test
    void generatedCreatePublishesAnEventCorrelatedToItsRequest() throws Exception {
        var messages = new ArrayList<EncodedMessage>();
        try (var ignored = bus.subscribe("showcase.customer-registered", "lineage-test", messages::add)) {
            var response = mvc.perform(post("/customers")
                            .with(user("customer"))
                            .with(csrf())
                            .header(MessageLineageHeaders.MESSAGE_ID, "request-id")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"firstName":"Ada","lastName":"Lovelace","email":"ada@example.com"}
                                    """))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse();

            assertThat(response.getHeader(MessageLineageHeaders.MESSAGE_ID)).isEqualTo("request-id");
            assertThat(messages).singleElement().satisfies(message -> {
                assertThat(message.headers()).containsEntry(MessageLineageHeaders.CORRELATION_IDS, "request-id");
                assertThat(message.headers().get(MessageLineageHeaders.MESSAGE_ID)).isNotBlank()
                        .isNotEqualTo("request-id");
            });
        }
    }

    @Test
    void multicastHandlerCorrelatesEveryPublishedEventToTheConsumedEvent() throws Exception {
        var customer = shop.registerCustomer();
        var product = shop.stockedProduct(10).id();
        orders.createOrder(customer, product, 1, BigDecimal.TEN);
        orders.createOrder(customer, product, 1, BigDecimal.TEN);
        var causes = new ArrayList<EncodedMessage>();
        var cancellations = new ArrayList<EncodedMessage>();
        try (var ignoredCause = bus.subscribe("showcase.customer-deactivated", "cause", causes::add);
             var ignoredEvents = bus.subscribe("showcase.order", "cancellations", cancellations::add)) {
            mvc.perform(post("/customers/{id}/deactivation", customer)
                            .with(user("customer")).with(csrf())
                            .header(MessageLineageHeaders.MESSAGE_ID, "deactivate-request"))
                    .andExpect(status().isOk());

            assertThat(causes).hasSize(1);
            var eventId = causes.getFirst().headers().get(MessageLineageHeaders.MESSAGE_ID);
            assertThat(causes.getFirst().headers())
                    .containsEntry(MessageLineageHeaders.CORRELATION_IDS, "deactivate-request");
            assertThat(cancellations).hasSize(2).allSatisfy(message ->
                    assertThat(message.headers()).containsEntry(MessageLineageHeaders.CORRELATION_IDS, eventId));
        }
    }

    @Test
    void asyncCommitPublishesWithRequestLineageAndProcessesItsOwnEvent() throws Exception {
        var order = orders.createOrder(shop.registerCustomer(), shop.stockedProduct(10).id(), 1, BigDecimal.TEN);
        var invoice = invoices.findInvoices(Pageable.unpaged(), order).getContent().getFirst();
        var payments = new ArrayList<EncodedMessage>();
        try (var ignored = bus.subscribe("showcase.invoice-paid", "payment", payments::add)) {
            mvc.perform(post("/invoices/{id}/payment", invoice.id().id())
                            .with(user("customer")).with(csrf())
                            .header(MessageLineageHeaders.MESSAGE_ID, "payment-request"))
                    .andExpect(status().isAccepted());

            assertThat(payments).singleElement().satisfies(message -> assertThat(message.headers())
                    .containsEntry(MessageLineageHeaders.CORRELATION_IDS, "payment-request"));
            assertThat(invoices.findInvoices(Pageable.unpaged(), order).getContent().getFirst().status())
                    .isEqualTo(InvoiceStatus.PAID);
        }
    }
}
