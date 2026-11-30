package be.appify.prefab.thymeleaf;

/**
 * A link of the navigation as shown on one page.
 *
 * @param label   the link text
 * @param href    the target path, without the context path of the application
 * @param current whether the page that is shown belongs to this link
 */
public record NavigationItem(String label, String href, boolean current) {
}
