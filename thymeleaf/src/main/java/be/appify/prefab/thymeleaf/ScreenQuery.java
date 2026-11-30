package be.appify.prefab.thymeleaf;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Sort;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * The state of a list screen: page, page size, sort and filter values. It lives in the URL query string, so a list can
 * be bookmarked, shared and used without JavaScript.
 *
 * @param page    the zero-based page
 * @param size    the page size
 * @param sort    the requested sort as {@code property,direction}; empty when the request does not sort
 * @param filters the set filters by query parameter
 */
public record ScreenQuery(int page, int size, Optional<String> sort, Map<String, String> filters) {

    /** Copies the filters so that the record stays immutable. */
    public ScreenQuery {
        filters = Collections.unmodifiableMap(new LinkedHashMap<>(filters));
    }

    /**
     * Normalizes the query parameters of a request: a negative page becomes the first page and the page size stays
     * between 1 and {@link Screens#MAX_PAGE_SIZE}.
     *
     * @param page    the requested page
     * @param size    the requested page size
     * @param sort    the requested sort, or {@code null}
     * @param filters the set filters by query parameter, in display order
     * @return the state
     */
    public static ScreenQuery of(int page, int size, String sort, Map<String, String> filters) {
        return new ScreenQuery(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), Screens.MAX_PAGE_SIZE),
                Optional.ofNullable(Screens.blankToNull(sort)),
                new LinkedHashMap<>(filters));
    }

    /**
     * The requested sort, restricted to what the screen offers: a property that is not sortable is ignored rather than
     * passed on to the service.
     *
     * @param sortable the properties the list can be sorted by
     * @return the sort, or empty when the request does not sort or asks for something else
     */
    public Optional<Sort> sort(Set<String> sortable) {
        return sort.map(value -> value.split(",", 2))
                .filter(parts -> sortable.contains(parts[0]))
                .map(parts -> Sort.by(parts.length > 1
                        ? Sort.Direction.fromOptionalString(parts[1]).orElse(Sort.Direction.ASC)
                        : Sort.Direction.ASC, parts[0]));
    }

    /**
     * Builds the URL of the list for a page and sort, keeping the filters and the page size.
     *
     * @param basePath the path of the list
     * @param page     the page to link to
     * @param sort     the sort to link to, or empty for the default sort
     * @return the URL with query string
     */
    public String href(String basePath, int page, Optional<String> sort) {
        var url = UriComponentsBuilder.fromPath(basePath);
        filters.forEach((name, value) -> url.queryParam(name, value));
        sort.ifPresent(value -> url.queryParam("sort", value));
        if (size != Screens.DEFAULT_PAGE_SIZE) {
            url.queryParam("size", size);
        }
        if (page > 0) {
            url.queryParam("page", page);
        }
        return url.encode().build().toUriString();
    }
}
