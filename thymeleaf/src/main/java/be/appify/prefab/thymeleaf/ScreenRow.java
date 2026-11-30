package be.appify.prefab.thymeleaf;

import java.util.List;
import java.util.Optional;

/**
 * One row of a list: the cells in column order and, when the aggregate has a detail screen, the link to it.
 *
 * @param id    the id of the aggregate or view the row shows
 * @param href  the detail screen of the row
 * @param cells the cells, in the order of the list's columns
 */
public record ScreenRow(String id, Optional<String> href, List<ScreenField> cells) {

    /** Copies the cells so that the record stays immutable. */
    public ScreenRow {
        cells = List.copyOf(cells);
    }

    /**
     * The cell that carries the link to the row's detail screen: the first one that does not link elsewhere itself,
     * because a link cannot contain a link.
     *
     * @return the index of the cell, or {@code -1} when the row has no detail screen or every cell links elsewhere
     */
    public int linkedCell() {
        if (href.isEmpty()) {
            return -1;
        }
        for (var i = 0; i < cells.size(); i++) {
            if (cells.get(i).href().isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Creates a row.
     *
     * @param id    the id of the aggregate or view the row shows
     * @param href  the detail screen of the row; {@code null} when there is none
     * @param cells the cells
     * @return the row
     */
    public static ScreenRow of(String id, String href, List<ScreenField> cells) {
        return new ScreenRow(id, Optional.ofNullable(href), cells);
    }
}
