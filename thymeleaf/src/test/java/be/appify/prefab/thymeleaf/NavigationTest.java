package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import be.appify.prefab.core.logging.LogCapture;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class NavigationTest {
    private static final NavigationEntry PRODUCTS = NavigationEntry.of("products", "Products", "/ui/products");
    private static final NavigationEntry CATEGORIES = NavigationEntry.of("categories", "Categories", "/ui/categories");
    private static final NavigationEntry ORDERS = NavigationEntry.of("orders", "Orders", "/ui/orders");

    @Test
    void sortsEntriesByOrderAndThenByLabel() {
        var navigation = navigation(settings(List.of(), Map.of()), PRODUCTS, ORDERS.withOrder(1), CATEGORIES);

        assertThat(labels(navigation.groups("/ui"), "")).containsExactly("Orders", "Categories", "Products");
    }

    @Test
    void listsTheTopLevelFirstThenTheConfiguredGroupsInOrderAndTheRestAlphabetically() {
        var navigation = navigation(settings(List.of("Sales", "Catalog"), Map.of()),
                PRODUCTS.inGroup("Catalog"), ORDERS.inGroup("Sales"), CATEGORIES.inGroup("Admin"),
                NavigationEntry.of("home", "Dashboard", "/ui/dashboard"));

        assertThat(navigation.groups("/ui")).extracting(NavigationGroup::name)
                .containsExactly("", "Sales", "Catalog", "Admin");
    }

    @Test
    void appliesTheConfiguredGroupOrderLabelAndVisibilityByKey() {
        var navigation = navigation(settings(List.of("Shop"), Map.of(
                "products", new PrefabThymeleafProperties.Item("Shop", 2, "Our products", false),
                "categories", new PrefabThymeleafProperties.Item("Shop", 1, null, false),
                "orders", new PrefabThymeleafProperties.Item(null, null, null, true))), PRODUCTS, CATEGORIES, ORDERS);

        var groups = navigation.groups("/ui");

        assertThat(groups).extracting(NavigationGroup::name).containsExactly("Shop");
        assertThat(labels(groups, "Shop")).containsExactly("Categories", "Our products");
    }

    @Test
    void anEmptyConfiguredGroupMovesTheEntryToTheTopLevel() {
        var navigation = navigation(settings(List.of(),
                Map.of("products", new PrefabThymeleafProperties.Item("", null, null, false))),
                PRODUCTS.inGroup("Catalog"));

        assertThat(navigation.groups("/ui")).extracting(NavigationGroup::name).containsExactly("");
    }

    @Test
    void marksTheEntryOfThePageAndOfThePagesBelowItAsCurrent() {
        var navigation = navigation(settings(List.of(), Map.of()), PRODUCTS, CATEGORIES);

        assertThat(navigation.groups("/ui/products/p-1/edit").getFirst().items())
                .extracting(NavigationItem::label, NavigationItem::current)
                .containsExactly(tuple("Categories", false),
                        tuple("Products", true));
    }

    @Test
    void doesNotMistakeAPathThatMerelyStartsWithTheSameLettersForTheCurrentPage() {
        var navigation = navigation(settings(List.of(), Map.of()), PRODUCTS);

        assertThat(navigation.groups("/ui/products-archive").getFirst().items())
                .extracting(NavigationItem::current).containsExactly(false);
    }

    @Test
    void leavesOutAContributorThatTheCurrentUserMayNotUse() {
        NavigationContributor denied = () -> {
            throw new AccessDeniedException("no");
        };
        var navigation = new Navigation(() -> List.of(denied, () -> List.of(PRODUCTS)), settings(List.of(), Map.of()));

        assertThat(labels(navigation.groups("/ui"), "")).containsExactly("Products");
    }

    @Test
    void showsAnEntryOnceWhenTwoContributorsUseTheSameKey() {
        try (var log = LogCapture.of(Navigation.class)) {
            var navigation = navigation(settings(List.of(), Map.of()), PRODUCTS,
                    NavigationEntry.of("products", "Other products", "/other"));

            assertThat(labels(navigation.groups("/ui"), "")).containsExactly("Products");
            assertThat(log.messages()).containsExactly(
                    "Navigation entry 'products' is contributed more than once; the first one is shown");
        }
    }

    @Test
    void failsOnAnUnexpectedErrorOfAContributorInsteadOfHidingIt() {
        NavigationContributor broken = () -> {
            throw new IllegalStateException("broken");
        };
        var navigation = new Navigation(() -> List.of(broken), settings(List.of(), Map.of()));

        assertThatThrownBy(() -> navigation.groups("/ui"))
                .isInstanceOf(IllegalStateException.class);
    }

    private static Navigation navigation(PrefabThymeleafProperties.Navigation settings, NavigationEntry... entries) {
        return new Navigation(() -> List.of(() -> List.of(entries)), settings);
    }

    private static PrefabThymeleafProperties.Navigation settings(
            List<String> groups,
            Map<String, PrefabThymeleafProperties.Item> items
    ) {
        return new PrefabThymeleafProperties.Navigation(groups, items);
    }

    private static List<String> labels(List<NavigationGroup> groups, String group) {
        return groups.stream().filter(candidate -> candidate.name().equals(group)).findFirst().orElseThrow()
                .items().stream().map(NavigationItem::label).toList();
    }
}
