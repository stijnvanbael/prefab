package be.appify.prefab.thymeleaf;

/** Implemented by the generated screen controllers to tell the shell where their screens live. */
public interface ScreenRouteProvider {

    /**
     * The route of the aggregate or view. Unlike a navigation entry it does not depend on the current user: it only
     * names a step of a path.
     *
     * @return the route
     */
    ScreenRoute route();
}
