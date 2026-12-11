package be.appify.prefab.core.service;

import be.appify.prefab.core.problem.BadRequestException;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ListPagingTest {
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "title");
    private static final Set<String> SORTABLE = Set.of("title", "author");

    private final ListPaging paging = new ListPaging(100);

    @Test
    void appliesDefaultSortWhenRequestIsUnsorted() {
        var resolved = paging.resolve(PageRequest.of(2, 10), DEFAULT_SORT, SORTABLE);

        assertThat(resolved).isEqualTo(PageRequest.of(2, 10, DEFAULT_SORT));
    }

    @Test
    void keepsRequestedSort() {
        var requested = PageRequest.of(0, 10, Sort.by("author"));

        assertThat(paging.resolve(requested, DEFAULT_SORT, SORTABLE)).isEqualTo(requested);
    }

    @Test
    void capsPageSize() {
        var resolved = paging.resolve(PageRequest.of(1, 5000), Sort.unsorted(), SORTABLE);

        assertThat(resolved.getPageSize()).isEqualTo(100);
        assertThat(resolved.getPageNumber()).isEqualTo(1);
    }

    @Test
    void keepsPageSizeBelowTheCap() {
        assertThat(paging.resolve(PageRequest.of(0, 100), Sort.unsorted(), SORTABLE).getPageSize()).isEqualTo(100);
        assertThat(paging.resolve(PageRequest.of(0, 20), Sort.unsorted(), SORTABLE).getPageSize()).isEqualTo(20);
    }

    @Test
    void limitsUnpagedRequestsToTheFirstPageOfMaximumSize() {
        var resolved = paging.resolve(Pageable.unpaged(), DEFAULT_SORT, SORTABLE);

        assertThat(resolved).isEqualTo(PageRequest.of(0, 100, DEFAULT_SORT));
    }

    @Test
    void rejectsSortByPropertyThatIsNotSortable() {
        var requested = PageRequest.of(0, 10, Sort.by("passwordHash"));

        assertThatThrownBy(() -> paging.resolve(requested, DEFAULT_SORT, SORTABLE))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Sorting by 'passwordHash' is not supported");
    }

    @Test
    void rejectsMaximumBelowOne() {
        assertThatThrownBy(() -> new ListPaging(0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("prefab.list.max-page-size");
    }
}
