package be.appify.prefab.thymeleaf;

/** A screen with a heading, which the shell also uses as the last step of the breadcrumbs. */
public interface Titled {

    /**
     * The heading of the screen.
     *
     * @return the heading
     */
    String title();
}
