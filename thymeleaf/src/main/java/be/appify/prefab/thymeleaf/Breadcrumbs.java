package be.appify.prefab.thymeleaf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Builds the breadcrumbs of a page from its path. The routes of the generated screens mirror the aggregate hierarchy,
 * so the parent path of a child is part of its URL, such as {@code /ui/products/42/product-variants/7}. Every prefix of
 * the path is named by the route that matches it: the collection by its plural, an item by its singular. The last
 * step is the page itself and is not a link.
 */
public class Breadcrumbs {
    // The create form lives at {collection}/new, which is not an item of the collection
    private static final String NEW = "new";

    private final Supplier<List<ScreenRoute>> routes;
    private final Navigation navigation;
    private final String homePath;
    private final ScreenAuthorization authorization;

    /**
     * Creates the breadcrumb builder.
     *
     * @param routes     the routes of the generated screens; asked on first use, because a screen controller provides
     *                   its own route
     * @param navigation names the pages of the application that are not generated screens
     * @param homePath   the path of the landing page, which is the first step
     */
    public Breadcrumbs(Supplier<List<ScreenRoute>> routes, Navigation navigation, String homePath) {
        this(routes, navigation, homePath, ScreenAuthorization.allowAll());
    }

    /**
     * Creates the breadcrumb builder with operation visibility checks.
     *
     * @param routes        the generated screen routes
     * @param navigation    names the pages of the application that are not generated screens
     * @param homePath      the path of the landing page
     * @param authorization evaluates generated operation access expressions
     */
    public Breadcrumbs(
            Supplier<List<ScreenRoute>> routes,
            Navigation navigation,
            String homePath,
            ScreenAuthorization authorization
    ) {
        this.routes = routes;
        this.navigation = navigation;
        this.homePath = homePath;
        this.authorization = authorization;
    }

    /**
     * The steps from the landing page to a page.
     *
     * @param path   the path of the page, without context path
     * @param screen the screen model of the page, when it has a heading; names the last step
     * @return the steps; just the landing page when the page is the landing page
     */
    public List<Breadcrumb> trail(String path, Object screen) {
        var home = new Breadcrumb("Home", Optional.of(homePath));
        var segments = segmentsOf(path);
        if (path.equals(homePath) || segments.isEmpty()) {
            return List.of(new Breadcrumb("Home", Optional.empty()));
        }
        var steps = new ArrayList<Breadcrumb>();
        steps.add(home);
        var all = routes.get();
        var prefix = new StringBuilder();
        for (var i = 0; i < segments.size(); i++) {
            prefix.append('/').append(segments.get(i));
            if (prefix.toString().equals(homePath) || homePath.startsWith(prefix.toString() + "/")) {
                continue;
            }
            var last = i == segments.size() - 1;
            var step = stepAt(all, segments.subList(0, i + 1), prefix.toString(), last);
            if (last) {
                steps.add(new Breadcrumb(currentLabel(screen, step), Optional.empty()));
            } else {
                step.ifPresent(steps::add);
            }
        }
        return steps;
    }

    private Optional<Breadcrumb> stepAt(List<ScreenRoute> all, List<String> segments, String href, boolean last) {
        var collection = all.stream().filter(route -> route.matches(segments)).findFirst();
        if (collection.isPresent()) {
            var route = collection.get();
            return Optional.of(new Breadcrumb(
                    route.plural(),
                    route.list() && authorization.allows(route.listAccess()) ? Optional.of(href) : Optional.empty()));
        }
        var parent = segments.subList(0, segments.size() - 1);
        var item = segments.getLast().equals(NEW) ? Optional.<ScreenRoute>empty()
                : all.stream().filter(route -> route.matches(parent)).findFirst();
        if (item.isPresent()) {
            var route = item.get();
            return Optional.of(new Breadcrumb(
                    route.singular(),
                    route.detail() && authorization.allows(route.detailAccess()) ? Optional.of(href) : Optional.empty()));
        }
        return navigation.labelOf(href).map(label -> new Breadcrumb(label, Optional.of(href)))
                .or(() -> last ? Optional.of(new Breadcrumb(humanize(segments.getLast()), Optional.empty()))
                        : Optional.empty());
    }

    private static String currentLabel(Object screen, Optional<Breadcrumb> step) {
        if (screen instanceof Titled titled && !titled.title().isBlank()) {
            return titled.title();
        }
        return step.map(Breadcrumb::label).orElse("");
    }

    private static List<String> segmentsOf(String path) {
        return Arrays.stream(path.split("/")).filter(segment -> !segment.isEmpty()).toList();
    }

    private static String humanize(String segment) {
        return Screens.humanize(segment.replace('-', '_'));
    }
}
