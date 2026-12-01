package be.appify.prefab.thymeleaf;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * A list screen: a table with sort links, filter inputs and previous/next links, all plain links and forms.
 *
 * @param title      the heading
 * @param basePath   the path of the list, which is also the action of the filter form
 * @param columns    the columns with their sort links
 * @param filters    the filters with the values of the current request
 * @param rows       the rows of the current page
 * @param query      the state of the list in the URL
 * @param totalItems the number of items over all pages
 * @param totalPages the number of pages
 * @param previous   the link to the previous page; empty on the first page
 * @param next       the link to the next page; empty on the last page
 * @param clear      the link that resets the filters; empty when no filter is set
 * @param up         the link to the parent screen of a child list
 * @param create     the link to the form that creates an item
 */
public record ListScreen(
        String title,
        String basePath,
        List<ScreenColumn> columns,
        List<ScreenFilter> filters,
        List<ScreenRow> rows,
        ScreenQuery query,
        long totalItems,
        int totalPages,
        Optional<String> previous,
        Optional<String> next,
        Optional<String> clear,
        Optional<ScreenLink> up,
        Optional<ScreenLink> create
) implements Titled {

    /** Copies the lists so that the record stays immutable. */
    public ListScreen {
        columns = List.copyOf(columns);
        filters = List.copyOf(filters);
        rows = List.copyOf(rows);
    }

    /**
     * Builds the screen for a page of results.
     *
     * @param title   the heading
     * @param path    the path of the list
     * @param columns the declared columns
     * @param filters the declared filters
     * @param query   the state of the list in the URL
     * @param result  the page the generated service answered with
     * @param mapper  maps an item of the page to a row
     * @param <T>     the aggregate or view type
     * @return the screen
     */
    public static <T> ListScreen of(
            String title,
            String path,
            List<ScreenColumn> columns,
            List<ScreenFilter> filters,
            ScreenQuery query,
            Page<T> result,
            Function<T, ScreenRow> mapper
    ) {
        var rows = result.getContent().stream().map(mapper).toList();
        var page = result.getNumber();
        return new ListScreen(
                title,
                path,
                columns.stream().map(column -> withSortLink(column, path, query)).toList(),
                filters.stream().map(filter -> filter.withValue(query.filters().getOrDefault(filter.name(), ""))).toList(),
                rows,
                query,
                result.getTotalElements(),
                result.getTotalPages(),
                page > 0 ? Optional.of(query.href(path, page - 1, query.sort())) : Optional.empty(),
                page + 1 < result.getTotalPages()
                        ? Optional.of(query.href(path, page + 1, query.sort())) : Optional.empty(),
                query.filters().isEmpty() ? Optional.empty() : Optional.of(clearHref(path, query)),
                Optional.empty(),
                Optional.empty());
    }

    /**
     * Adds the link to the parent screen of a child list.
     *
     * @param link the link
     * @return the screen with that link
     */
    public ListScreen withUp(ScreenLink link) {
        return new ListScreen(title, basePath, columns, filters, rows, query, totalItems, totalPages, previous, next,
                clear, Optional.of(link), create);
    }

    /**
     * Adds the link to the form that creates an item.
     *
     * @param link the link
     * @return the screen with that link
     */
    public ListScreen withCreate(ScreenLink link) {
        return new ListScreen(title, basePath, columns, filters, rows, query, totalItems, totalPages, previous, next,
                clear, up, Optional.of(link));
    }

    /**
     * Whether the list has no rows.
     *
     * @return {@code true} when nothing is shown
     */
    public boolean empty() {
        return rows.isEmpty();
    }

    /**
     * Whether a filter narrows the list.
     *
     * @return {@code true} when at least one filter is set
     */
    public boolean filtered() {
        return !query.filters().isEmpty();
    }

    /**
     * The one-based number of the current page.
     *
     * @return the page number as shown
     */
    public int pageNumber() {
        return query.page() + 1;
    }

    /**
     * Whether the list has more than one page.
     *
     * @return {@code true} when previous or next links exist
     */
    public boolean paged() {
        return previous.isPresent() || next.isPresent();
    }

    private static String clearHref(String path, ScreenQuery query) {
        return new ScreenQuery(0, query.size(), query.sort(), Map.of()).href(path, 0, query.sort());
    }

    // Clicking the active column flips its direction; any other sortable column starts ascending
    private static ScreenColumn withSortLink(ScreenColumn column, String path, ScreenQuery query) {
        if (!column.sortable()) {
            return column;
        }
        var current = query.sort().map(value -> value.split(",", 2)).filter(parts -> parts[0].equals(column.name()));
        var descending = current.filter(parts -> parts.length > 1 && parts[1].equalsIgnoreCase("desc")).isPresent();
        var ascending = current.isPresent() && !descending;
        var target = column.name() + (ascending ? ",desc" : ",asc");
        return new ScreenColumn(column.name(), column.label(), true,
                Optional.of(query.href(path, 0, Optional.of(target))),
                descending ? "descending" : ascending ? "ascending" : "none", column.screen());
    }
}
