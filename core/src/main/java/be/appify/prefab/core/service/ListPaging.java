package be.appify.prefab.core.service;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import java.util.Collection;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Applies the rules of a generated list operation to the paging a caller asks for: the sort must be allowed, an empty
 * sort becomes the default sort of the operation, and the page size is capped.
 *
 * <p>The rules live in the service layer, so they hold for every frontend instead of depending on the REST controller
 * (Spring Data web resolves {@code @SortDefault} and {@code max-page-size} for REST requests only). The cap is the
 * {@code prefab.list.max-page-size} property. A request for more rows gets the maximum, like Spring Data web does, and
 * an unpaged request gets the first page of the maximum size.</p>
 */
@GeneratedCodeSupport
public final class ListPaging {
    private final int maxPageSize;

    /**
     * Creates the rules with a page size cap.
     *
     * @param maxPageSize
     *         the largest page size a list operation returns; at least 1
     * @throws IllegalArgumentException
     *         when the maximum is smaller than 1
     */
    public ListPaging(int maxPageSize) {
        if (maxPageSize < 1) {
            throw new IllegalArgumentException(
                    "prefab.list.max-page-size must be at least 1 but was %d".formatted(maxPageSize));
        }
        this.maxPageSize = maxPageSize;
    }

    /**
     * Returns the paging a list operation executes.
     *
     * @param requested
     *         the paging requested by the caller
     * @param defaultSort
     *         the sort that applies when the caller did not ask for one
     * @param sortableProperties
     *         the properties a caller may sort by; a nested property such as {@code address.city} is allowed when its
     *         first segment is listed
     * @return the paging to execute
     * @throws be.appify.prefab.core.problem.BadRequestException
     *         when the requested sort contains a property that is not sortable
     */
    public Pageable resolve(Pageable requested, Sort defaultSort, Collection<String> sortableProperties) {
        SortRestrictions.requireSortableBy(requested, sortableProperties);
        var sort = requested.getSort().isSorted() ? requested.getSort() : defaultSort;
        if (requested.isUnpaged()) {
            return PageRequest.of(0, maxPageSize, sort);
        }
        return PageRequest.of(requested.getPageNumber(), Math.min(requested.getPageSize(), maxPageSize), sort);
    }
}
