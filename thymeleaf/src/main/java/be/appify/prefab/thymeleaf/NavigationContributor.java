package be.appify.prefab.thymeleaf;

import java.util.List;

/**
 * Adds links to the main navigation and the landing page. The generated screen controllers implement it for every
 * exposed aggregate and view; an application implements it as a bean to add its own pages, which then appear next to
 * the generated ones.
 *
 * <p>The shell leaves a contributor out when asking for its entries fails with an access exception, so annotate
 * {@link #entries()} with the access rule of the page to hide the link from people who may not open it. Hiding a link
 * is a convenience, not the enforcement: the page itself must still be protected.
 */
public interface NavigationContributor {

    /**
     * The links to show for the current user.
     *
     * @return the entries; empty when there is nothing to show
     */
    List<NavigationEntry> entries();
}
