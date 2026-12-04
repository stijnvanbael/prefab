package be.appify.prefab.example.showcase.invoicing;

import be.appify.prefab.core.service.Reference;
import be.appify.prefab.test.domain.CapturingDomainEventPublisher;
import be.appify.prefab.test.domain.PublishedEventsExtension;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(PublishedEventsExtension.class)
class InvoiceTest {

    @Test
    void pay_publishesPaymentAndReturnsTheUnchangedInvoice(CapturingDomainEventPublisher events) {
        var invoice = new Invoice(Reference.fromId("invoice-1"), 1L, Reference.fromId("order-1"),
                Reference.fromId("customer-1"), BigDecimal.TEN, InvoiceStatus.OPEN);

        var result = invoice.pay();

        assertThat(result).isSameAs(invoice);
        assertThat(events.publishedEventsOf(InvoicePaid.class))
                .containsExactly(new InvoicePaid(invoice.id(), BigDecimal.TEN));
    }
}
