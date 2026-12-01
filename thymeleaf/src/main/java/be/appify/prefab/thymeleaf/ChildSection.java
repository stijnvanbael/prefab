package be.appify.prefab.thymeleaf;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * The children of one type that a parent's detail screen lists, with a link to the full child list.
 *
 * @param list the first page of the children, as a list screen of its own
 */
public record ChildSection(ListScreen list) {

    /**
     * Builds the section from the first page of children, as answered by the child's generated service scoped to the
     * parent.
     *
     * @param title   the heading, such as {@code Product variants}
     * @param path    the path of the child list under the parent
     * @param columns the columns of the child list
     * @param result  the first page of children
     * @param mapper  maps a child to a row
     * @param <T>     the child type
     * @return the section
     */
    public static <T> ChildSection of(
            String title,
            String path,
            List<ScreenColumn> columns,
            Page<T> result,
            Function<T, ScreenRow> mapper
    ) {
        var query = ScreenQuery.of(0, Screens.CHILD_PAGE_SIZE, null, Map.of());
        var plain = columns.stream().map(column -> new ScreenColumn(column.name(), column.label(), false,
                Optional.empty(), "none", column.screen())).toList();
        return new ChildSection(ListScreen.of(title, path, plain, List.of(), query, result, mapper));
    }

    /**
     * Whether the section has more children than it shows.
     *
     * @return {@code true} when the full child list has further rows
     */
    public boolean truncated() {
        return list.totalItems() > list.rows().size();
    }
}
