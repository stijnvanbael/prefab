package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import be.appify.prefab.core.service.Reference;
import be.appify.prefab.thymeleaf.fixture.Category;
import be.appify.prefab.thymeleaf.fixture.application.CategoryQuery;
import be.appify.prefab.thymeleaf.fixture.application.ProductQuery;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

/** The default theme meets WCAG 2.2 AA for contrast, focus visibility and form labelling (TASK-418). */
class ThemeAccessibilityTest {
    private static final Path STATIC = Path.of("src/main/resources/META-INF/prefab/thymeleaf/static");
    private static final Path TEMPLATES = Path.of("src/main/resources/META-INF/prefab/thymeleaf/templates");
    private static final Pattern CONTROL = Pattern.compile("<(input|select|textarea)\\b([^>]*)>");
    private static final Pattern LABEL_FOR = Pattern.compile("<label\\b[^>]*\\bfor=\"([^\"]+)\"");

    @Test
    void everyTokenPairHasEnoughContrastInTheLightAndTheDarkScheme() {
        assertThat(ThemeAccessibility.contrastViolations(read(STATIC.resolve("tokens.css")))).isEmpty();
    }

    @Test
    void theCheckerReportsFaintTokens() {
        var faint = read(STATIC.resolve("tokens.css")).replace("--prefab-color-muted: #4b535c", "--prefab-color-muted: #aaaaaa");

        assertThat(ThemeAccessibility.contrastViolations(faint))
                .anyMatch(violation -> violation.startsWith("light: --prefab-color-muted on --prefab-color-bg"));
    }

    @Test
    void theCheckerAppliesTheDarkOverridesOfALaterStylesheetToTheDarkSchemeOnly() {
        var tokens = read(STATIC.resolve("tokens.css"));
        var overrides = ":root { --prefab-color-bg: #000000; }";

        assertThat(ThemeAccessibility.contrastViolations(tokens, overrides))
                .allMatch(violation -> violation.startsWith("light:") || violation.startsWith("dark:"))
                .anyMatch(violation -> violation.contains("--prefab-color-fg on --prefab-color-bg"));
    }

    @Test
    void theComponentStylesheetUsesNoLiteralColor() {
        assertThat(ThemeAccessibility.hardCodedColors(read(STATIC.resolve("components.css")))).isEmpty();
    }

    @Test
    void noTemplateHardCodesAColorOrAStyle() throws IOException {
        try (var templates = Files.walk(TEMPLATES)) {
            var offenders = templates.filter(path -> path.toString().endsWith(".html")).filter(path -> {
                var html = read(path);
                return !ThemeAccessibility.hardCodedColors(html).isEmpty() || html.contains("<style")
                        || html.contains(" style=");
            }).toList();

            assertThat(offenders).isEmpty();
        }
    }

    @Test
    void focusIsAlwaysVisible() {
        assertThat(ThemeAccessibility.focusViolations(read(STATIC.resolve("components.css")))).isEmpty();
    }

    @Test
    void everyInputOfEveryFormHasALabel() throws Exception {
        var fixture = new ScreenFixture();
        when(fixture.categories.getList(any(CategoryQuery.class))).thenReturn(new PageImpl<>(
                List.of(new Category(new Reference<>("cat-1"), 0, "Tools")), PageRequest.of(0, 200), 1));
        when(fixture.products.getById("p-1")).thenReturn(Optional.of(ListScreenTest.product("p-1", "Anvil")));
        var unlabelled = new ArrayList<String>();

        for (var url : List.of("/ui/products/new", "/ui/bookings/new", "/ui/categories/new", "/ui/products/p-1/rename")) {
            unlabelled.addAll(unlabelledControls(url, page(fixture, url)));
        }

        assertThat(unlabelled).isEmpty();
    }

    @Test
    void everyFilterOfAListHasALabel() throws Exception {
        var fixture = new ScreenFixture();
        when(fixture.products.getList(any(ProductQuery.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        assertThat(unlabelledControls("/ui/products", page(fixture, "/ui/products"))).isEmpty();
    }

    @Test
    void everyPageDeclaresItsLanguageTitleSkipLinkAndMainLandmark() throws Exception {
        var html = page(new ScreenFixture(), "/ui");

        assertThat(html).contains("<html lang=\"en\">", "<title>", "class=\"prefab-skip-link\"", "<main id=\"main\"");
    }

    @Test
    void theCheckerFindsAnInputWithoutLabel() {
        assertThat(unlabelledControls("test", "<input id=\"a\" type=\"text\"><label for=\"b\">B</label>"))
                .hasSize(1);
        assertThat(unlabelledControls("test", "<input id=\"a\" type=\"text\" aria-label=\"A\">")).isEmpty();
        assertThat(unlabelledControls("test", "<input type=\"hidden\" name=\"x\"><button>Go</button>")).isEmpty();
    }

    private static List<String> unlabelledControls(String page, String html) {
        var labelled = new HashSet<String>();
        var labels = LABEL_FOR.matcher(html);
        while (labels.find()) {
            labelled.add(labels.group(1));
        }
        var unlabelled = new ArrayList<String>();
        var controls = CONTROL.matcher(html);
        while (controls.find()) {
            var attributes = controls.group(2);
            if (attributes.matches("(?s).*\\btype=\"(hidden|submit|button)\".*")
                    || attributes.contains("aria-label=") || attributes.contains("aria-labelledby=")) {
                continue;
            }
            var id = Pattern.compile("\\bid=\"([^\"]+)\"").matcher(attributes);
            if (!id.find() || !labelled.contains(id.group(1))) {
                unlabelled.add(page + ": " + controls.group());
            }
        }
        return unlabelled;
    }

    private static String page(ScreenFixture fixture, String url) throws Exception {
        var response = fixture.mvc.perform(get(url)).andReturn().getResponse();
        assertThat(response.getStatus()).as(url).isEqualTo(200);
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + path, e);
        }
    }
}
