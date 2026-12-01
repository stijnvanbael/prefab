package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

class TemplateOverridesTest {
    private static final ScreenTemplateManifest PRODUCT = new ScreenTemplateManifest(
            "com.example.Product", Set.of("list", "detail"), Map.of("name", "java.lang.String"));

    @Test
    void resolvesScreenFragmentsAndFieldWidgetsByLayerThenBySpecificity(@TempDir Path temp) throws Exception {
        var application = temp.resolve("application");
        var theme = temp.resolve("theme");
        write(application, "templates", "prefab/fragments/screens/com.example.Product/detail/heading.html");
        write(application, "templates", "prefab/widgets/types/java.lang.String.html");
        write(theme, "META-INF/prefab/themes/test/templates",
                "prefab/fragments/screens/com.example.Product/detail/heading.html");
        write(theme, "META-INF/prefab/themes/test/templates",
                "prefab/widgets/fields/com.example.Product/name.html");
        var overrides = overrides(application, theme);

        assertThat(overrides.fragment("com.example.Product", "detail", "heading", "prefab/fragments/page-heading"))
                .isEqualTo("prefab/fragments/screens/com.example.Product/detail/heading");
        assertThat(overrides.widget("com.example.Product", "name", "java.lang.String", "prefab/widgets/text"))
                .isEqualTo("prefab/widgets/types/java.lang.String");

        Files.delete(application.resolve("templates/prefab/fragments/screens/com.example.Product/detail/heading.html"));
        assertThat(overrides.fragment("com.example.Product", "detail", "heading", "prefab/fragments/page-heading"))
                .isEqualTo("prefab/fragments/screens/com.example.Product/detail/heading");

        write(application, "templates", "prefab/widgets/fields/com.example.Product/name.html");
        assertThat(overrides.widget("com.example.Product", "name", "java.lang.String", "prefab/widgets/text"))
                .isEqualTo("prefab/widgets/fields/com.example.Product/name");
    }

    @Test
    void fallsBackToBuiltInWidgetWhenNoOverrideExists(@TempDir Path temp) throws Exception {
        assertThat(overrides(temp.resolve("application"), temp.resolve("theme"))
                .widget("com.example.Product", "name", "java.lang.String", "prefab/widgets/text"))
                .isEqualTo("prefab/widgets/text");
    }

    @Test
    void resolvesInputWidgetsByLayerThenBySpecificity(@TempDir Path temp) throws Exception {
        var application = temp.resolve("application");
        var theme = temp.resolve("theme");
        write(application, "templates", "prefab/inputs/types/java.lang.String.html");
        write(theme, "META-INF/prefab/themes/test/templates",
                "prefab/inputs/fields/com.example.Product/locations[].latitude.html");
        var overrides = overrides(application, theme);

        assertThat(overrides.input("com.example.Product", "locations[4].latitude", "double", "prefab/inputs/number"))
                .isEqualTo("prefab/inputs/fields/com.example.Product/locations[].latitude");

        write(application, "templates", "prefab/inputs/types/double.html");
        assertThat(overrides.input("com.example.Product", "locations[4].latitude", "double", "prefab/inputs/number"))
                .isEqualTo("prefab/inputs/types/double");
    }

    @Test
    void reportsAnOverrideForAFieldRemovedFromTheManifest(@TempDir Path temp) throws Exception {
        write(temp.resolve("application"), "templates", "prefab/widgets/fields/com.example.Product/oldName.html");

        assertThatThrownBy(() -> overrides(temp.resolve("application"), temp.resolve("theme")).validate(List.of(PRODUCT)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prefab/widgets/fields/com.example.Product/oldName.html");
    }

    @Test
    void reportsAnOverrideForAFieldRemovedFromTheForm(@TempDir Path temp) throws Exception {
        write(temp.resolve("application"), "templates", "prefab/inputs/fields/com.example.Product/oldName.html");

        assertThatThrownBy(() -> overrides(temp.resolve("application"), temp.resolve("theme")).validate(List.of(PRODUCT)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prefab/inputs/fields/com.example.Product/oldName.html");
    }

    @Test
    void reportsAnOverrideForAFieldTypeRemovedFromTheManifest(@TempDir Path temp) throws Exception {
        write(temp.resolve("application"), "templates", "prefab/widgets/types/java.time.LocalDate.html");

        assertThatThrownBy(() -> overrides(temp.resolve("application"), temp.resolve("theme")).validate(List.of(PRODUCT)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prefab/widgets/types/java.time.LocalDate.html");
    }

    @Test
    void reportsAnOverrideForAFragmentRemovedFromTheScreen(@TempDir Path temp) throws Exception {
        write(temp.resolve("theme"), "META-INF/prefab/themes/test/templates",
                "prefab/fragments/screens/com.example.Product/detail/old-heading.html");

        assertThatThrownBy(() -> overrides(temp.resolve("application"), temp.resolve("theme")).validate(List.of(PRODUCT)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prefab/fragments/screens/com.example.Product/detail/old-heading.html");
    }

    @Test
    void acceptsNestedRecordFieldsAndGenericPageOverrides(@TempDir Path temp) throws Exception {
        var app = temp.resolve("application");
        write(app, "templates", "prefab/screens/landing.html");
        write(app, "templates", "prefab/widgets/fields/com.example.Product/address.city.html");
        write(app, "templates", "prefab/inputs/fields/com.example.Product/locations[].latitude.html");
        var manifest = ScreenTemplateManifest.of("com.example.Product", Set.of("form"), Map.of(), Request.class);
        var overrides = overrides(app, temp.resolve("theme"));

        assertThat(manifest.fields()).containsKeys(
                "address", "address.city", "locations", "locations[].latitude", "locations[].longitude");
        overrides.validate(List.of(manifest));
    }

    @Test
    void reportsWhenTheResourceLoaderCannotValidateOverridePaths() {
        var overrides = new TemplateOverrides(new DefaultResourceLoader());

        assertThatThrownBy(() -> overrides.validate(List.of(PRODUCT)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("the resource loader does not support resource patterns");
    }

    @Test
    void reportsAnOverrideForARemovedScreenKind(@TempDir Path temp) throws Exception {
        write(temp.resolve("application"), "templates", "prefab/screens/com.example.Product/confirm.html");

        assertThatThrownBy(() -> overrides(temp.resolve("application"), temp.resolve("theme")).validate(List.of(PRODUCT)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prefab/screens/com.example.Product/confirm.html");
    }

    @Test
    void reportsAnOverrideForAFieldThatWasRemovedFromTheAggregate(@TempDir Path temp) throws Exception {
        write(temp.resolve("theme"), "META-INF/prefab/themes/test/templates",
                "prefab/widgets/fields/com.example.Product/oldName.html");

        assertThatThrownBy(() -> overrides(temp.resolve("application"), temp.resolve("theme")).validate(List.of(PRODUCT)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prefab/widgets/fields/com.example.Product/oldName.html");
    }

    private static TemplateOverrides overrides(Path application, Path theme) throws Exception {
        Files.createDirectories(application);
        Files.createDirectories(theme);
        var loader = new URLClassLoader(new URL[]{application.toUri().toURL(), theme.toUri().toURL()}, null);
        return new TemplateOverrides(new PathMatchingResourcePatternResolver(loader), List.of(
                "classpath:/templates/",
                "classpath:/META-INF/prefab/themes/test/templates/"));
    }

    private static void write(Path root, String prefix, String relative) throws IOException {
        var file = root.resolve(prefix).resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "<html></html>");
    }

    private record Request(Address address, List<Coordinate> locations) {}

    private record Address(String city) {}

    private record Coordinate(double latitude, double longitude) {}
}
