package be.appify.prefab.postgres.spring.data.jdbc;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RecordShapeTest {

    @Test
    void shapeIsComputedOncePerClass() {
        assertThat(RecordShape.of(Sku.class)).isSameAs(RecordShape.of(Sku.class));
    }

    @Test
    void singleFieldRecordIsUnwrappable() {
        var shape = RecordShape.of(Sku.class);

        assertThat(shape.isSingleFieldRecord()).isTrue();
        assertThat(shape.isUnwrappable()).isTrue();
        assertThat(shape.wrapsMultiFieldRecord()).isFalse();
        assertThat(shape.singleComponent().type()).isEqualTo(String.class);
    }

    @Test
    void nestedSingleFieldRecordsAreUnwrappable() {
        var shape = RecordShape.of(WrappedSku.class);

        assertThat(shape.isUnwrappable()).isTrue();
        assertThat(shape.singleComponent().type()).isEqualTo(Sku.class);
    }

    @Test
    void singleFieldRecordWrappingMultiFieldRecordIsNotUnwrappable() {
        var shape = RecordShape.of(WrappedMoney.class);

        assertThat(shape.isSingleFieldRecord()).isTrue();
        assertThat(shape.wrapsMultiFieldRecord()).isTrue();
        assertThat(shape.isUnwrappable()).isFalse();
    }

    @Test
    void multiFieldRecordIsNotSingleField() {
        var shape = RecordShape.of(Money.class);

        assertThat(shape.isSingleFieldRecord()).isFalse();
        assertThat(shape.isUnwrappable()).isFalse();
        assertThat(shape.components()).extracting(RecordShape.Component::name).containsExactly("amount", "currency");
        assertThat(shape.componentTypes()).containsExactly(Integer.class, String.class);
    }

    @Test
    void nonRecordHasNoComponents() {
        var shape = RecordShape.of(String.class);

        assertThat(shape.components()).isEmpty();
        assertThat(shape.isSingleFieldRecord()).isFalse();
        assertThat(shape.isUnwrappable()).isFalse();
        assertThat(shape.wrapsMultiFieldRecord()).isFalse();
    }

    @Test
    void singleComponentOfNonSingleFieldRecordIsRejected() {
        var shape = RecordShape.of(Money.class);

        assertThatThrownBy(shape::singleComponent)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(Money.class.getName());
    }

    @Test
    void readsComponentsAndInvokesCanonicalConstructor() {
        var shape = RecordShape.of(Money.class);
        var money = new Money(10, "EUR");

        var values = shape.components().stream().map(component -> component.read(money)).toList();
        var copy = shape.newInstance(values.toArray());

        assertThat(values).isEqualTo(List.of(10, "EUR"));
        assertThat(copy).isEqualTo(money);
    }

    @Test
    void constructorFailureKeepsTheCause() {
        var shape = RecordShape.of(Positive.class);

        assertThatThrownBy(() -> shape.newInstance(-1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(Positive.class.getName())
                .hasRootCauseInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void inaccessibleRecordsCanBeClassifiedButNotInstantiated() {
        var shape = RecordShape.of(Hidden.class);

        assertThat(shape.isUnwrappable()).isTrue();
        assertThatThrownBy(() -> shape.newInstance("x")).isInstanceOf(IllegalStateException.class);
    }

    public record Sku(String value) {
    }

    public record WrappedSku(Sku sku) {
    }

    public record Money(Integer amount, String currency) {
    }

    public record WrappedMoney(Money money) {
    }

    public record Positive(Integer value) {
        public Positive {
            if (value < 0) {
                throw new IllegalArgumentException("negative");
            }
        }
    }

    private record Hidden(String value) {
    }
}
