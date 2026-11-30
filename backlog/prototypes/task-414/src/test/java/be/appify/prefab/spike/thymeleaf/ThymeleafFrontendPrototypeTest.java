package be.appify.prefab.spike.thymeleaf;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import static org.assertj.core.api.Assertions.assertThat;

class ThymeleafFrontendPrototypeTest {

    @Test
    void rendersListDetailAndCreateForProductAndChildProductVariant() {
        var productList = render(configuredTheme("light"), "prefab/screens/list", Map.of(
                "title", "Products",
                "columns", List.of("Name", "Category", "Price"),
                "rows", List.of(List.of("Desk lamp", "Lighting", "49.95"))));
        var productDetail = render(configuredTheme("light"), "prefab/screens/product/detail", Map.of(
                "title", "Desk lamp",
                "fields", List.of(
                        field("name", "Name", "Desk lamp", "prefab/widgets/text"),
                        field("category", "Category", "Lighting", "prefab/widgets/reference"),
                        field("price", "Price", "49.95", "prefab/widgets/field/product.price"))));
        var productCreate = render(configuredTheme("light"), "prefab/screens/create", Map.of(
                "title", "Create product",
                "fields", List.of(
                        field("name", "Name", "", "prefab/widgets/text"),
                        field("category", "Category", "", "prefab/widgets/reference"),
                        field("price", "Price", "", "prefab/widgets/field/product.price"))));

        var variantList = render(configuredTheme("light"), "prefab/screens/list", Map.of(
                "title", "Variants for Desk lamp",
                "columns", List.of("SKU", "Label"),
                "rows", List.of(List.of("LAMP-BLK", "Black"))));
        var variantDetail = render(configuredTheme("light"), "prefab/screens/product-variant/detail", Map.of(
                "title", "Black",
                "fields", List.of(
                        field("product", "Product", "Desk lamp", "prefab/widgets/reference"),
                        field("sku", "SKU", "LAMP-BLK", "prefab/widgets/text"),
                        field("label", "Label", "Black", "prefab/widgets/text"))));
        var variantCreate = render(configuredTheme("light"), "prefab/screens/create", Map.of(
                "title", "Create variant for Desk lamp",
                "parent", "Desk lamp",
                "fields", List.of(
                        field("sku", "SKU", "", "prefab/widgets/text"),
                        field("label", "Label", "", "prefab/widgets/text"))));

        assertThat(productList).contains("Desk lamp", "Lighting", "49.95");
        assertThat(productDetail).contains("Desk lamp", "Lighting", "49.95");
        assertThat(productCreate).contains("name=\"name\"", "name=\"category\"", "name=\"price\"");
        assertThat(variantList).contains("LAMP-BLK", "Black");
        assertThat(variantDetail).contains("Desk lamp", "LAMP-BLK", "Black");
        assertThat(variantCreate).contains("Create variant for Desk lamp", "name=\"sku\"", "name=\"label\"");
    }

    @Test
    void applicationOverridesOnePageFragmentAndFieldWidgetWithoutCopyingOtherFields() {
        var html = render(configuredTheme("light"), "prefab/screens/product/detail", Map.of(
                "title", "Desk lamp",
                "fields", List.of(
                        field("name", "Name", "Desk lamp", "prefab/widgets/text"),
                        field("price", "Price", "49.95", "prefab/widgets/field/product.price"))));
        var createForm = render(configuredTheme("light"), "prefab/screens/create", Map.of(
                "title", "Create product",
                "fields", List.of(
                        field("name", "Name", "", "prefab/widgets/text"),
                        field("price", "Price", "49.95", "prefab/widgets/field/product.price"))));

        assertThat(html)
                .contains("data-app-page=\"product-detail\"")
                .contains("data-app-fragment=\"page-title\"")
                .contains("Desk lamp");
        assertThat(createForm)
                .contains("data-app-widget=\"product-price\"")
                .contains("data-prefab-widget=\"text\"");

        var variantDetail = render(configuredTheme("light"), "prefab/screens/product-variant/detail", Map.of(
                "title", "Black",
                "fields", List.of(field("label", "Label", "Black", "prefab/widgets/text"))));
        assertThat(variantDetail)
                .contains("data-prefab-page=\"product-variant-detail\"")
                .contains("data-app-fragment=\"page-title\"");
    }

    @Test
    void themeIsSelectedByConfigurationAndApplicationLayerStillWins() {
        var light = render(configuredTheme("light"), "prefab/screens/list", Map.of(
                "title", "Products", "columns", List.of("Name"), "rows", List.of()));
        var dark = render(configuredTheme("dark"), "prefab/screens/list", Map.of(
                "title", "Products", "columns", List.of("Name"), "rows", List.of()));

        assertThat(light)
                .contains("/prefab/themes/light/tokens.css")
                .contains("data-theme=\"light\"")
                .contains("data-app-fragment=\"page-title\"");
        assertThat(dark)
                .contains("/prefab/themes/dark/tokens.css")
                .contains("data-theme=\"dark\"")
                .contains("data-app-fragment=\"page-title\"");
        assertThat(getClass().getClassLoader().getResource(
                "META-INF/prefab/themes/light/static/prefab/themes/light/tokens.css")).isNotNull();
        assertThat(getClass().getClassLoader().getResource(
                "META-INF/prefab/themes/dark/static/prefab/themes/dark/tokens.css")).isNotNull();
    }

    private static String render(String theme, String template, Map<String, Object> variables) {
        var context = new Context(Locale.ROOT);
        context.setVariables(variables);
        context.setVariable("themeId", theme);
        context.setVariable("themeCss", "/prefab/themes/" + theme + "/tokens.css");
        return engine(theme).process(template, context);
    }

    private static Map<String, String> configuredTheme(String themeId) {
        return Map.of("prefab.thymeleaf.theme", themeId);
    }

    private static String render(Map<String, String> configuration, String template, Map<String, Object> variables) {
        var theme = configuration.getOrDefault("prefab.thymeleaf.theme", "default");
        return render(theme, template, variables);
    }

    private static SpringTemplateEngine engine(String theme) {
        var engine = new SpringTemplateEngine();
        engine.addTemplateResolver(resolver("templates/", 1));
        engine.addTemplateResolver(resolver("META-INF/prefab/themes/" + theme + "/templates/", 2));
        engine.addTemplateResolver(resolver("META-INF/prefab/thymeleaf/templates/", 3));
        return engine;
    }

    private static ClassLoaderTemplateResolver resolver(String prefix, int order) {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix(prefix);
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setOrder(order);
        resolver.setCheckExistence(true);
        resolver.setCacheable(false);
        return resolver;
    }

    private static Map<String, Object> field(String name, String label, String value, String widgetTemplate) {
        return Map.of("name", name, "label", label, "value", value, "widgetTemplate", widgetTemplate);
    }
}
