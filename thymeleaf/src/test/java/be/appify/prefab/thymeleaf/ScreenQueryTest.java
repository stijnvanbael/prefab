package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

class ScreenQueryTest {

    @Test
    void keepsThePageSizeWithinBounds() {
        assertThat(ScreenQuery.of(0, 0, null, Map.of()).size()).isEqualTo(1);
        assertThat(ScreenQuery.of(0, 5000, null, Map.of()).size()).isEqualTo(Screens.MAX_PAGE_SIZE);
        assertThat(ScreenQuery.of(-3, 20, null, Map.of()).page()).isZero();
    }

    @Test
    void parsesTheSortOfAnAllowedProperty() {
        var query = ScreenQuery.of(0, 20, "price,desc", Map.of());

        assertThat(query.sort(Set.of("price"))).contains(Sort.by(Sort.Direction.DESC, "price"));
        assertThat(ScreenQuery.of(0, 20, "price", Map.of()).sort(Set.of("price")))
                .contains(Sort.by(Sort.Direction.ASC, "price"));
        assertThat(ScreenQuery.of(0, 20, "price,sideways", Map.of()).sort(Set.of("price")))
                .contains(Sort.by(Sort.Direction.ASC, "price"));
    }

    @Test
    void ignoresASortThatTheListDoesNotOffer() {
        assertThat(ScreenQuery.of(0, 20, "secret,asc", Map.of()).sort(Set.of("price"))).isEmpty();
        assertThat(ScreenQuery.of(0, 20, "  ", Map.of()).sort(Set.of("price"))).isEmpty();
    }

    @Test
    void buildsLinksThatKeepFiltersSortAndPageSize() {
        var query = ScreenQuery.of(2, 50, "name,asc", Map.of("brand", "Acme & Sons"));

        assertThat(query.href("/ui/products", 3, query.sort()))
                .isEqualTo("/ui/products?brand=Acme%20%26%20Sons&sort=name,asc&size=50&page=3");
        assertThat(query.href("/ui/products", 0, Optional.empty()))
                .isEqualTo("/ui/products?brand=Acme%20%26%20Sons&size=50");
    }

    @Test
    void leavesTheDefaultsOutOfTheUrl() {
        assertThat(ScreenQuery.of(0, Screens.DEFAULT_PAGE_SIZE, null, Map.of()).href("/ui/products", 0, Optional.empty()))
                .isEqualTo("/ui/products");
    }
}
