package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;

import be.appify.prefab.core.service.Reference;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScreenRowTest {

    @Test
    void linksTheFirstCellThatDoesNotLinkElsewhere() {
        var row = ScreenRow.of("1", "/ui/orders/1", List.of(
                ScreenField.reference("customer", Reference.fromId("c"), "/ui/customers"),
                ScreenField.text("status", "PLACED")));

        assertThat(row.linkedCell()).isEqualTo(1);
    }

    @Test
    void hasNoLinkedCellWhenEveryCellLinksElsewhereOrTheRowHasNoDetailScreen() {
        var references = List.of(ScreenField.reference("customer", Reference.fromId("c"), "/ui/customers"));

        assertThat(ScreenRow.of("1", "/ui/orders/1", references).linkedCell()).isEqualTo(-1);
        assertThat(ScreenRow.of("1", null, List.of(ScreenField.text("status", "PLACED"))).linkedCell()).isEqualTo(-1);
    }
}
