package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BreadcrumbsTest {
    private static final List<ScreenRoute> ROUTES = List.of(
            new ScreenRoute("/ui/products", "Product", "Products", true, true),
            new ScreenRoute("/ui/products/{}/product-variants", "Product variant", "Product variants", true, true),
            new ScreenRoute("/ui/forms", "Form", "Forms", false, false));
    private static final Navigation NAVIGATION = new Navigation(
            () -> List.of(() -> List.of(NavigationEntry.of("reports", "Reports", "/ui/reports"))),
            new PrefabThymeleafProperties.Navigation(List.of(), Map.of()));
    private final Breadcrumbs breadcrumbs = new Breadcrumbs(() -> ROUTES, NAVIGATION, "/ui");

    @Test
    void theLandingPageHasOnlyItself() {
        assertThat(breadcrumbs.trail("/ui", null)).containsExactly(new Breadcrumb("Home", Optional.empty()));
    }

    @Test
    void aListFollowsTheLandingPage() {
        assertThat(steps("/ui/products", null)).containsExactly("Home>/ui", "Products");
    }

    @Test
    void aDetailScreenIsAnItemOfItsList() {
        assertThat(steps("/ui/products/p-1", () -> "Product")).containsExactly("Home>/ui", "Products>/ui/products",
                "Product");
    }

    @Test
    void aChildScreenFollowsTheParentPath() {
        assertThat(steps("/ui/products/p-1/product-variants/v-1", () -> "Product variant")).containsExactly(
                "Home>/ui", "Products>/ui/products", "Product>/ui/products/p-1",
                "Product variants>/ui/products/p-1/product-variants", "Product variant");
    }

    @Test
    void aChildListFollowsItsParent() {
        assertThat(steps("/ui/products/p-1/product-variants", () -> "Product variants")).containsExactly(
                "Home>/ui", "Products>/ui/products", "Product>/ui/products/p-1", "Product variants");
    }

    @Test
    void aFormOfAnItemFollowsTheItemAndNamesItselfByItsHeading() {
        assertThat(steps("/ui/products/p-1/edit", () -> "Edit product")).containsExactly("Home>/ui",
                "Products>/ui/products", "Product>/ui/products/p-1", "Edit product");
    }

    @Test
    void theCreateFormIsNotAnItemOfTheList() {
        assertThat(steps("/ui/products/new", () -> "New product")).containsExactly("Home>/ui",
                "Products>/ui/products", "New product");
    }

    @Test
    void aStepWithoutAScreenIsNotALink() {
        assertThat(steps("/ui/forms/f-1", () -> "Form")).containsExactly("Home>/ui", "Forms", "Form");
    }

    @Test
    void anApplicationPageIsNamedByItsNavigationEntryOrItsPath() {
        assertThat(steps("/ui/reports", null)).containsExactly("Home>/ui", "Reports");
        assertThat(steps("/ui/year-end-summary", null)).containsExactly("Home>/ui", "Year end summary");
    }

    private List<String> steps(String path, Titled screen) {
        return breadcrumbs.trail(path, screen).stream()
                .map(step -> step.href().map(href -> step.label() + ">" + href).orElse(step.label())).toList();
    }
}
