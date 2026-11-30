package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;

import be.appify.prefab.core.service.Reference;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class FormValuesTest {

    @Test
    void prefillsTheShapeOfARequestFromAnAggregateAsText() {
        var source = new Stored(Reference.fromId("s-1"), "Anvil", new BigDecimal("12.50"), Mode.FAST,
                new Address("Main St", "Ghent"), List.of(new Item("a"), new Item("b")), List.of("x", "y"),
                LocalDate.of(2026, 1, 2), Instant.parse("2026-01-02T03:04:05Z"), "secret");

        var values = FormValues.prefill(source, Request.class,
                Set.of("name", "price", "mode", "address", "items", "tags", "day", "moment", "owner"));

        assertThat(values.shown("name")).isEqualTo("Anvil");
        assertThat(values.shown("price")).isEqualTo("12.50");
        assertThat(values.shown("mode")).isEqualTo("FAST");
        assertThat(values.shown("address.street")).isEqualTo("Main St");
        assertThat(values.shown("items[1].label")).isEqualTo("b");
        assertThat(values.shown("tags[1]")).isEqualTo("y");
        assertThat(values.shown("day")).isEqualTo("2026-01-02");
        assertThat(values.shown("moment")).isEqualTo("2026-01-02T03:04:05");
        assertThat(values.indexes("items")).containsExactly(0, 1);
    }

    @Test
    void neverPrefillsAFieldThatTheScreensDoNotShow() {
        var source = new Stored(Reference.fromId("s-1"), "Anvil", BigDecimal.ONE, Mode.SLOW, null, List.of(),
                List.of(), null, null, "secret");

        var values = FormValues.prefill(source, Request.class, Set.of("name"));

        assertThat(values.shown("name")).isEqualTo("Anvil");
        assertThat(values.shown("secret")).isEmpty();
        assertThat(values.shown("price")).isEmpty();
    }

    @Test
    void readsTheSubmittedRequestIncludingTheNumberOfRowsAndTheAddButton() {
        var request = new MockHttpServletRequest();
        request.addParameter("name", "Anvil");
        request.addParameter("_rows:items", "3");
        request.addParameter("_add", "items");

        var values = FormValues.of(request);

        assertThat(values.shown("name")).isEqualTo("Anvil");
        assertThat(values.rows("items")).isEqualTo(3);
        assertThat(values.addRequested()).contains("items");
    }

    @Test
    void ignoresARowCountThatIsNotANumberOrIsAbsurd() {
        var values = FormValues.ofTexts(java.util.Map.of("_rows:a", "lots", "_rows:b", "100000"));

        assertThat(values.rows("a")).isZero();
        assertThat(values.rows("b")).isEqualTo(50);
    }

    enum Mode { FAST, SLOW }

    record Address(String street, String city) {
    }

    record Item(String label) {
    }

    record Stored(Reference<Stored> id, String name, BigDecimal price, Mode mode, Address address, List<Item> items,
            List<String> tags, LocalDate day, Instant moment, String secret) {
    }

    record Request(String name, BigDecimal price, Mode mode, Address address, List<Item> items, List<String> tags,
            LocalDate day, Instant moment, String secret, Reference<Stored> owner) {
    }
}
