package be.appify.prefab.thymeleaf;

import java.util.List;
import java.util.Optional;

/**
 * A detail screen: every response field of one aggregate or view, links to the list and parent screens and the
 * child aggregates listed on the page.
 *
 * @param title    the heading
 * @param id       the id of the aggregate or view
 * @param fields   the fields, in record component order
 * @param list     the link back to the list; empty when the aggregate has no list screen
 * @param parent   the link to the parent's detail screen of a child aggregate
 * @param children the child aggregates that are listed on the page
 */
public record DetailScreen(
        String title,
        String id,
        List<ScreenField> fields,
        Optional<ScreenLink> list,
        Optional<ScreenLink> parent,
        List<ChildSection> children
) {

    /** Copies the lists so that the record stays immutable. */
    public DetailScreen {
        fields = List.copyOf(fields);
        children = List.copyOf(children);
    }

    /**
     * Creates a detail screen without links or children.
     *
     * @param title  the heading
     * @param id     the id of the aggregate or view
     * @param fields the fields
     * @return the screen
     */
    public static DetailScreen of(String title, String id, List<ScreenField> fields) {
        return new DetailScreen(title, id, fields, Optional.empty(), Optional.empty(), List.of());
    }

    /**
     * Adds the link back to the list.
     *
     * @param link the link
     * @return the screen with that link
     */
    public DetailScreen withList(ScreenLink link) {
        return new DetailScreen(title, id, fields, Optional.of(link), parent, children);
    }

    /**
     * Adds the link to the parent's detail screen.
     *
     * @param link the link
     * @return the screen with that link
     */
    public DetailScreen withParent(ScreenLink link) {
        return new DetailScreen(title, id, fields, list, Optional.of(link), children);
    }

    /**
     * Adds the child aggregates listed on the page.
     *
     * @param sections the children
     * @return the screen with those children
     */
    public DetailScreen withChildren(List<ChildSection> sections) {
        return new DetailScreen(title, id, fields, list, parent, sections);
    }
}
