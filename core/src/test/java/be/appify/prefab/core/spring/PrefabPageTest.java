package be.appify.prefab.core.spring;

import be.appify.prefab.core.spring.PrefabPage.PageMetadata;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PrefabPageTest {

    @Test
    void exposesItsContentAndMetadata() {
        var page = new PrefabPage<>(List.of("a", "b"), new PageMetadata(2, 1, 5, 3));

        assertThat(page.getContent()).containsExactly("a", "b");
        assertThat(page.page()).isEqualTo(new PageMetadata(2, 1, 5, 3));
        assertThat(page.getSize()).isEqualTo(2);
        assertThat(page.getNumber()).isEqualTo(1);
        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(page.getNumberOfElements()).isEqualTo(2);
    }

    @Test
    void takesTheTotalPagesFromItsMetadata() {
        var page = new PrefabPage<>(List.of("a"), new PageMetadata(10, 0, 1, 7));

        assertThat(page.getTotalPages()).isEqualTo(7);
    }

    @ParameterizedTest
    @CsvSource({
            "0, 3, false, true, true, false",
            "1, 3, true, true, false, false",
            "2, 3, true, false, false, true",
            "0, 1, false, false, true, true"
    })
    void navigatesBetweenPages(int number, int totalPages, boolean hasPrevious, boolean hasNext, boolean first,
            boolean last) {
        var page = new PrefabPage<>(List.of("a", "b"), new PageMetadata(2, number, 2L * totalPages, totalPages));

        assertThat(page.hasPrevious()).isEqualTo(hasPrevious);
        assertThat(page.hasNext()).isEqualTo(hasNext);
        assertThat(page.isFirst()).isEqualTo(first);
        assertThat(page.isLast()).isEqualTo(last);
    }

    @Test
    void derivesThePageablesOfItsNeighbours() {
        var page = new PrefabPage<>(List.of("c", "d"), new PageMetadata(2, 1, 6, 3));

        assertThat(page.getPageable()).isEqualTo(PageRequest.of(1, 2));
        assertThat(page.nextPageable()).isEqualTo(PageRequest.of(2, 2));
        assertThat(page.previousPageable()).isEqualTo(PageRequest.of(0, 2));
    }

    @Test
    void hasNoNeighbourPageablesOnItsOnlyPage() {
        var page = new PrefabPage<>(List.of("a"), new PageMetadata(2, 0, 1, 1));

        assertThat(page.nextPageable()).isEqualTo(Pageable.unpaged());
        assertThat(page.previousPageable()).isEqualTo(Pageable.unpaged());
        assertThat(page.nextOrLastPageable()).isEqualTo(PageRequest.of(0, 2));
    }

    @Test
    void reportsAnEmptyUnpagedResultOfSizeZeroAsOneUnpagedPage() {
        var page = new PrefabPage<String>(List.of(), new PageMetadata(0, 0, 0, 1));

        assertThat(page.getTotalPages()).isEqualTo(1);
        assertThat(page.hasContent()).isFalse();
        assertThat(page.hasNext()).isFalse();
        assertThat(page.isLast()).isTrue();
        assertThat(page.getPageable()).isEqualTo(Pageable.unpaged());
        assertThat(page.nextPageable()).isEqualTo(Pageable.unpaged());
        assertThat(page.previousOrFirstPageable()).isEqualTo(Pageable.unpaged());
    }

    @Test
    void reportsNoSortBecauseThePagedJsonCarriesNone() {
        var page = new PrefabPage<>(List.of("a", "b"), new PageMetadata(2, 0, 4, 2));

        assertThat(page.getSort()).isEqualTo(Sort.unsorted());
        assertThat(page.nextPageable().getSort()).isEqualTo(Sort.unsorted());
    }

    @Test
    void mapsItsContentAndKeepsItsMetadata() {
        var metadata = new PageMetadata(2, 0, 3, 2);
        var page = new PrefabPage<>(List.of("a", "bb"), metadata);

        var lengths = page.map(String::length);

        assertThat(lengths).isEqualTo(new PrefabPage<>(List.of(1, 2), metadata));
    }

    @Test
    void readsTheJsonOfASpringDataPagedModel() {
        var jsonMapper = JsonMapper.builder().build();
        var spring = new PageImpl<>(List.of("c", "d"), PageRequest.of(1, 2), 5);
        var json = jsonMapper.writeValueAsString(new PagedModel<>(spring));

        var page = jsonMapper.readValue(json, new TypeReference<PrefabPage<String>>() { });

        assertThat(page).isEqualTo(new PrefabPage<>(List.of("c", "d"), new PageMetadata(2, 1, 5, 3)));
    }

    @Test
    void rejectsNegativeMetadata() {
        assertThatThrownBy(() -> new PageMetadata(-1, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("size must not be negative, but was -1");
    }

    @Test
    void keepsItsContentFromChangingAfterConstruction() {
        var content = new ArrayList<>(List.of("a"));
        var page = new PrefabPage<>(content, new PageMetadata(1, 0, 1, 1));

        content.add("b");

        assertThat(page.getContent()).containsExactly("a");
    }
}
