package be.appify.prefab.thymeleaf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Assembles the main navigation from the contributors of the generated screens and of the application, applies the
 * configured order, grouping and visibility, and leaves out what the current user may not open.
 */
public class Navigation {
    private static final Logger log = LoggerFactory.getLogger(Navigation.class);

    private final Supplier<List<NavigationContributor>> contributors;
    private final PrefabThymeleafProperties.Navigation settings;

    /**
     * Creates the navigation.
     *
     * @param contributors the generated screen controllers and the application's own contributors. They are asked on
     *                     first use, not at construction, because a screen controller is itself a contributor
     * @param settings     the configured order, grouping and visibility
     */
    public Navigation(Supplier<List<NavigationContributor>> contributors, PrefabThymeleafProperties.Navigation settings) {
        this.contributors = contributors;
        this.settings = settings;
    }

    /**
     * The links the current user may open.
     *
     * @param path the path of the page that is shown, without context path; its link is marked as current
     * @return the groups: the top level first, then the configured groups in order, then the others alphabetically
     */
    public List<NavigationGroup> groups(String path) {
        var groups = new LinkedHashMap<String, List<NavigationEntry>>();
        entries().forEach(entry -> groups.computeIfAbsent(entry.group(), ignored -> new ArrayList<>()).add(entry));
        return groups.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(groupOrder()))
                .map(group -> new NavigationGroup(group.getKey(), group.getValue().stream()
                        .sorted(Comparator.comparingInt(NavigationEntry::order).thenComparing(NavigationEntry::label))
                        .map(entry -> new NavigationItem(entry.label(), entry.href(), isCurrent(entry, path)))
                        .toList()))
                .toList();
    }

    /**
     * The label of the link that leads to a path.
     *
     * @param href the path, without context path
     * @return the label, when a visible entry leads there
     */
    Optional<String> labelOf(String href) {
        return entries().stream().filter(entry -> entry.href().equals(href)).map(NavigationEntry::label).findFirst();
    }

    private List<NavigationEntry> entries() {
        var byKey = new LinkedHashMap<String, NavigationEntry>();
        contributors.get().stream()
                .flatMap(contributor -> entriesOf(contributor).stream())
                .forEach(entry -> {
                    if (byKey.putIfAbsent(entry.key(), entry) != null) {
                        log.warn("Navigation entry '{}' is contributed more than once; the first one is shown",
                                entry.key());
                    }
                });
        return byKey.values().stream()
                .filter(entry -> !hidden(entry))
                .map(this::configured)
                .toList();
    }

    private static List<NavigationEntry> entriesOf(NavigationContributor contributor) {
        try {
            return contributor.entries();
        } catch (RuntimeException e) {
            if (SecurityExceptions.isAccessDenied(e)) {
                log.debug("{} has no navigation entries for the current user", contributor.getClass().getSimpleName());
                return List.of();
            }
            throw e;
        }
    }

    private boolean hidden(NavigationEntry entry) {
        var item = settings.items().get(entry.key());
        return item != null && item.hidden();
    }

    private NavigationEntry configured(NavigationEntry entry) {
        var item = settings.items().get(entry.key());
        if (item == null) {
            return entry;
        }
        return new NavigationEntry(entry.key(), item.label() != null ? item.label() : entry.label(), entry.href(),
                item.group() != null ? item.group() : entry.group(),
                item.order() != null ? item.order() : entry.order());
    }

    // The top level first, then the configured headings in their order, then the remaining ones alphabetically
    private Comparator<String> groupOrder() {
        return Comparator.<String>comparingInt(group -> group.isEmpty() ? -1 : positionOf(group))
                .thenComparing(Comparator.naturalOrder());
    }

    private int positionOf(String group) {
        var position = settings.groups().indexOf(group);
        return position < 0 ? Integer.MAX_VALUE : position;
    }

    // An entry is current on its own page and below it, so that the list stays marked on the detail and form screens
    private static boolean isCurrent(NavigationEntry entry, String path) {
        return path.equals(entry.href()) || path.startsWith(entry.href() + "/");
    }
}
