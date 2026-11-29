package be.appify.prefab.core.service;

import be.appify.prefab.core.problem.BadRequestException;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SortRestrictionsTest {
    private static final Set<String> RESTRICTED = Set.of("passwordHash");

    @Test
    void rejectsSortByRestrictedProperty() {
        var pageable = PageRequest.of(0, 10, Sort.by("email", "passwordHash"));

        assertThatThrownBy(() -> SortRestrictions.rejectSortBy(pageable, RESTRICTED))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Sorting by 'passwordHash' is not supported");
    }

    @Test
    void allowsSortByOtherProperties() {
        var pageable = PageRequest.of(0, 10, Sort.by("email"));

        assertThatCode(() -> SortRestrictions.rejectSortBy(pageable, RESTRICTED)).doesNotThrowAnyException();
    }

    @Test
    void allowsUnsortedRequests() {
        assertThatCode(() -> SortRestrictions.rejectSortBy(PageRequest.of(0, 10), RESTRICTED))
                .doesNotThrowAnyException();
    }
}
