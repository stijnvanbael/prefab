package be.appify.prefab.core.service;

import be.appify.prefab.core.problem.BadRequestException;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SortRestrictionsTest {
    private static final Set<String> SORTABLE = Set.of("email", "address");

    @Test
    void rejectsSortByPropertyThatIsNotSortable() {
        var pageable = PageRequest.of(0, 10, Sort.by("email", "passwordHash"));

        assertThatThrownBy(() -> SortRestrictions.requireSortableBy(pageable, SORTABLE))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Sorting by 'passwordHash' is not supported");
    }

    @Test
    void allowsSortBySortableProperties() {
        var pageable = PageRequest.of(0, 10, Sort.by("email"));

        assertThatCode(() -> SortRestrictions.requireSortableBy(pageable, SORTABLE)).doesNotThrowAnyException();
    }

    @Test
    void allowsNestedPropertyOfSortableProperty() {
        var pageable = PageRequest.of(0, 10, Sort.by("address.city"));

        assertThatCode(() -> SortRestrictions.requireSortableBy(pageable, SORTABLE)).doesNotThrowAnyException();
    }

    @Test
    void rejectsNestedPropertyOfPropertyThatIsNotSortable() {
        var pageable = PageRequest.of(0, 10, Sort.by("profile.secret"));

        assertThatThrownBy(() -> SortRestrictions.requireSortableBy(pageable, SORTABLE))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Sorting by 'profile.secret' is not supported");
    }

    @Test
    void allowsUnsortedRequests() {
        assertThatCode(() -> SortRestrictions.requireSortableBy(PageRequest.of(0, 10), SORTABLE))
                .doesNotThrowAnyException();
    }
}
