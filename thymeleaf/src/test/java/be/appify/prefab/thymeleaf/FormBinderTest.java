package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;

import be.appify.prefab.core.service.Reference;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FormBinderTest {

    @Test
    void bindsScalarsOfEveryKindFromTheirText() {
        var binding = bind(Scalars.class, Map.of(
                "text", "hello", "count", "3", "ratio", "1.50", "flag", "on", "kind", "B",
                "day", "2026-12-24", "time", "08:30", "moment", "2026-12-24T10:15", "instant", "2026-12-24T10:15:30Z",
                "owner", "o-1"));

        assertThat(binding.errors()).isEmpty();
        assertThat(binding.value()).isEqualTo(new Scalars("hello", 3, new BigDecimal("1.50"), true, Kind.B,
                LocalDate.of(2026, 12, 24), LocalTime.of(8, 30), LocalDateTime.of(2026, 12, 24, 10, 15),
                Instant.parse("2026-12-24T10:15:30Z"), Reference.fromId("o-1")));
    }

    @Test
    void treatsBlankTextAsAbsentAndAnUncheckedBoxAsFalse() {
        var binding = bind(Scalars.class, Map.of("text", "  ", "count", "1"));

        assertThat(binding.errors()).isEmpty();
        assertThat(binding.value().text()).isNull();
        assertThat(binding.value().ratio()).isNull();
        assertThat(binding.value().flag()).isFalse();
    }

    @Test
    void reportsEachValueThatCannotBeConvertedAndKeepsTheOthers() {
        var binding = bind(Scalars.class, Map.of(
                "text", "ok", "count", "many", "ratio", "x", "kind", "Z", "day", "tomorrow", "time", "late",
                "moment", "soon"));

        assertThat(binding.errors()).containsOnlyKeys("count", "ratio", "kind", "day", "time", "moment");
        assertThat(binding.errors().get("count")).containsExactly("Enter a valid number.");
        assertThat(binding.errors().get("kind")).containsExactly("Choose one of the listed values.");
        assertThat(binding.errors().get("day")).containsExactly("Enter a valid date.");
        assertThat(binding.errors().get("moment")).containsExactly("Enter a valid date and time.");
        assertThat(binding.value().text()).isEqualTo("ok");
        assertThat(binding.values().shown("count")).isEqualTo("many");
    }

    @Test
    void needsAValueForAPrimitiveNumber() {
        var binding = bind(Scalars.class, Map.of("text", "x"));

        assertThat(binding.errors().get("count")).containsExactly("A value is required.");
    }

    @Test
    void bindsNestedRecordsAndLeavesAnEmptyOneOut() {
        var filled = bind(Order.class, Map.of("customer.name", "Ada", "customer.city", "Ghent"));
        var empty = bind(Order.class, Map.of("customer.name", "", "customer.city", ""));

        assertThat(filled.value().customer()).isEqualTo(new Customer("Ada", "Ghent"));
        assertThat(empty.value().customer()).isNull();
    }

    @Test
    void bindsListsAndNumbersTheRowsThatAreLeftAgain() {
        var texts = new LinkedHashMap<String, String>();
        texts.put("tags[0]", "a");
        texts.put("tags[1]", "");
        texts.put("tags[4]", "b");
        texts.put("lines[0].sku", "");
        texts.put("lines[0].quantity", "");
        texts.put("lines[3].sku", "X-1");
        texts.put("lines[3].quantity", "2");

        var binding = bind(Order.class, texts);

        assertThat(binding.value().tags()).containsExactly("a", "b");
        assertThat(binding.value().lines()).containsExactly(new Line("X-1", 2));
        assertThat(binding.values().shown("lines[0].sku")).isEqualTo("X-1");
        assertThat(binding.values().indexes("lines")).containsExactly(0);
        assertThat(binding.values().indexes("tags")).containsExactly(0, 1);
    }

    @Test
    void bindsASetInTheOrderOfTheRows() {
        var binding = bind(Tagged.class, Map.of("labels[0]", "x", "labels[1]", "y", "labels[2]", "x"));

        assertThat(binding.value().labels()).containsExactly("x", "y");
    }

    @Test
    void reportsAFailureOfTheRecordItselfAgainstTheForm() {
        var binding = bind(Strict.class, Map.of("value", "boom"));

        assertThat(binding.value()).isNull();
        assertThat(binding.errors().get("")).containsExactly("value must not be boom");
    }

    private static <T> FormBinder.Binding<T> bind(Class<T> type, Map<String, String> texts) {
        return FormBinder.bind(type, FormValues.ofTexts(texts));
    }

    enum Kind { A, B }

    record Scalars(String text, int count, BigDecimal ratio, boolean flag, Kind kind, LocalDate day, LocalTime time,
            LocalDateTime moment, Instant instant, Reference<Order> owner) {
    }

    record Customer(String name, String city) {
    }

    record Line(String sku, int quantity) {
    }

    record Order(Customer customer, List<String> tags, List<Line> lines) {
    }

    record Tagged(Set<String> labels) {
    }

    record Strict(String value) {
        Strict {
            if ("boom".equals(value)) {
                throw new IllegalArgumentException("value must not be boom");
            }
        }
    }
}
