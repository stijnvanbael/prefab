package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ScreensTest {

    @ParameterizedTest
    @CsvSource({
            "name,Name",
            "productVariant,Product variant",
            "priceGreaterThanOrEqual,Price greater than or equal",
            "URLPath,Url path",
            "order_total,Order total"
    })
    void humanizesNamesIntoReadableWords(String name, String expected) {
        assertThat(Screens.humanize(name)).isEqualTo(expected);
    }

    @Test
    void humanizesNothingAsNothing() {
        assertThat(Screens.humanize("")).isEmpty();
        assertThat(Screens.humanize(null)).isEmpty();
    }

    @Test
    void expandsPathPlaceholdersWithEncodedSegments() {
        assertThat(Screens.path("/ui/products/{}/variants", "a b/c")).isEqualTo("/ui/products/a%20b%2Fc/variants");
        assertThat(Screens.path("/ui/products")).isEqualTo("/ui/products");
        assertThat(Screens.child("/ui/products", "x?y")).isEqualTo("/ui/products/x%3Fy");
    }

    @Test
    void refusesMoreValuesThanThePathHasPlaceholders() {
        assertThatIllegalArgumentException().isThrownBy(() -> Screens.path("/ui/products", "1"))
                .withMessageContaining("/ui/products");
    }

    @Test
    void keepsOnlyTheFiltersThatAreSet() {
        assertThat(Screens.filterValues("brand", "Acme", "query", null, "price", " ", "rating", 3))
                .containsExactly(Map.entry("brand", "Acme"), Map.entry("rating", "3"));
    }

    @Test
    void treatsBlankFilterInputAsNotSet() {
        assertThat(Screens.blankToNull("  ")).isNull();
        assertThat(Screens.blankToNull(null)).isNull();
        assertThat(Screens.blankToNull(" x ")).isEqualTo("x");
    }
}
