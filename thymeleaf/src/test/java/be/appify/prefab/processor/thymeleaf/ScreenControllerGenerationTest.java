package be.appify.prefab.processor.thymeleaf;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ScreenControllerGenerationTest {
    // The fixtures are compiled with the processor in this module's test sources as well; a different package keeps the
    // compilation under test free of their generated classes
    private static final String FIXTURE_PACKAGE = "screens.catalog";
    private static final String SCREENS = FIXTURE_PACKAGE + ".infrastructure.thymeleaf.";
    private static final Path FIXTURES = Path.of("src/test/java/be/appify/prefab/thymeleaf/fixture");
    private static Compilation compilation;

    @BeforeAll
    static void compile() {
        compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sources("Category", "Product", "ProductVariant", "Article", "ProductSummary"));
    }

    @Test
    void compilesTogetherWithTheGeneratedApplicationLayer() {
        assertThat(compilation).succeeded();
    }

    @Test
    void generatesOneScreenControllerPerAggregateAndView() {
        assertThat(sourceNames()).contains(
                SCREENS + "ProductScreenController",
                SCREENS + "CategoryScreenController",
                SCREENS + "ProductVariantScreenController",
                SCREENS + "ArticleScreenController",
                SCREENS + "ProductSummaryScreenController");
    }

    @Test
    void screenControllerUsesUiRoutesAndTheGeneratedServiceButNoRestTypes() {
        var source = sourceOf(SCREENS + "ProductScreenController");
        assertThat(source).contains("@RequestMapping(path = \"/ui/products\")");
        assertThat(source).contains("ProductService service");
        assertThat(source).contains("service.getList(request)");
        assertThat(source).contains("service.getById(id)");
        assertThat(source).doesNotContain("ProductResponse").doesNotContain("RestController")
                .doesNotContain("ResponseEntity<ProductResponse>");
    }

    @Test
    void omittedFieldsNeverReachAScreen() {
        var source = sourceOf(SCREENS + "ProductScreenController");
        assertThat(source).doesNotContain("internalNote");
    }

    @Test
    void listShowsScalarFieldsAndSortsByThemButNotByTheIdVersionOrBinary() {
        var source = sourceOf(SCREENS + "ProductScreenController");
        assertThat(source).contains("ScreenColumn.of(\"name\", true)").contains("ScreenColumn.of(\"price\", true)")
                .contains("ScreenColumn.of(\"category\", false)");
        assertThat(source).doesNotContain("ScreenColumn.of(\"id\"").doesNotContain("ScreenColumn.of(\"version\"")
                .doesNotContain("ScreenColumn.of(\"image\"");
    }

    @Test
    void everyFilterBecomesAnInputBoundToItsQueryParameter() {
        var source = sourceOf(SCREENS + "ProductScreenController");
        assertThat(source).contains("ScreenFilter.of(\"query\", Filter.Operator.FULL_TEXT, FilterWidget.SEARCH)")
                .contains("ScreenFilter.of(\"brand\", Filter.Operator.EQUAL, FilterWidget.TEXT)")
                .contains("ScreenFilter.of(\"priceGreaterThanOrEqual\", Filter.Operator.GREATER_THAN_OR_EQUAL, "
                        + "FilterWidget.NUMBER)")
                .contains("ScreenFilter.of(\"priceLessThanOrEqual\", Filter.Operator.LESS_THAN_OR_EQUAL, "
                        + "FilterWidget.NUMBER)");
        assertThat(source).contains("request.query(Screens.blankToNull(queryFilter))")
                .contains("request.priceGreaterThanOrEqual(priceGreaterThanOrEqualFilter)");
    }

    @Test
    void offersAnInputForEveryFilterOperator() {
        var source = sourceOf(SCREENS + "ArticleScreenController");
        List.of("CONTAINS", "STARTS_WITH", "ENDS_WITH", "MATCHES_REGEX", "EQUAL", "GREATER_THAN", "LESS_THAN",
                        "GREATER_THAN_OR_EQUAL", "LESS_THAN_OR_EQUAL")
                .forEach(operator -> assertThat(source).contains("Filter.Operator." + operator));
        assertThat(source).contains("FilterWidget.SELECT).withOptions(Article.Status.class)")
                .contains("FilterWidget.BOOLEAN").contains("FilterWidget.DATE");
    }

    @Test
    void detailLinksReferencesToTheirScreensAndOffersTheDownload() {
        var source = sourceOf(SCREENS + "ProductScreenController");
        assertThat(source).contains("ScreenField.reference(\"category\", item.category(), \"/ui/categories\")");
        assertThat(source).contains("ScreenField.binary(\"image\", item.image(), Screens.child(Screens.child(base, id), "
                + "\"image\"))");
        assertThat(source).contains("@GetMapping(path = \"/{id}/image\")").contains("downloadImage");
    }

    @Test
    void childAggregateKeepsTheParentPathAndIsGuardedByTheParent() {
        var source = sourceOf(SCREENS + "ProductVariantScreenController");
        assertThat(source).contains("/ui/products/{productId}/product-variants");
        assertThat(source).contains("service.belongsToParent(productId, id)");
        assertThat(source).contains("request.productId(productId)");
        assertThat(source).contains("withParent(new ScreenLink(\"Product\", Screens.path(\"/ui/products/{}\", productId)))");
    }

    @Test
    void childAggregatePlugsIntoTheDetailScreenOfItsParent() {
        var source = sourceOf(SCREENS + "ProductVariantScreenController");
        assertThat(source).contains("implements ChildSectionProvider").contains("\"screens.catalog.Product\"");
        var parent = sourceOf(SCREENS + "ProductScreenController");
        assertThat(parent).contains("children.sectionsOf(SCREEN, id)");
    }

    @Test
    void viewsGetScreensOfTheirOwn() {
        var source = sourceOf(SCREENS + "ProductSummaryScreenController");
        assertThat(source).contains("/ui/product-summaries");
        assertThat(source).contains("service.getList(PageRequest.of(state.page(), state.size()), principal");
        assertThat(source).contains("service.getById(id, principal)");
        assertThat(source).contains("ScreenField.reference(\"product\", item.product(), \"/ui/products\")");
    }

    @Test
    void agentContextListsTheScreensOfEveryAggregate() throws IOException {
        var file = compilation.generatedFile(StandardLocation.CLASS_OUTPUT, "prefab/agent-context.md");

        assertThat(file).isPresent();
        var context = file.orElseThrow().getCharContent(true).toString();
        assertThat(context).contains("## Screens")
                .contains("`GET /ui/products` (list)")
                .contains("`GET /ui/products/{id}` (detail)")
                .contains("`GET /ui/products/{id}/image` (download)")
                .contains("`GET /ui/products/{productId}/product-variants/{id}` (detail)");
    }

    @Test
    void doesNotGenerateScreensWhenTheFrontendIsNotSelected() {
        var other = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.thymeleaf.default=explicit")
                .compile(sources("Category"));
        assertThat(other).succeeded();
        assertThat(other.generatedSourceFiles().stream().map(file -> file.getName()))
                .noneMatch(name -> name.contains("ScreenController"));
    }

    private static String sourceOf(String type) {
        var suffix = "/" + type.replace('.', '/') + ".java";
        return compilation.generatedSourceFiles().stream()
                .filter(file -> file.toUri().getPath().endsWith(suffix))
                .findFirst()
                .map(file -> {
                    try {
                        return file.getCharContent(true).toString().replaceAll("\\s+", " ")
                                .replace("( ", "(").replace(" )", ")");
                    } catch (IOException e) {
                        throw new IllegalStateException("Cannot read " + type, e);
                    }
                })
                .orElseThrow(() -> new IllegalArgumentException("Not generated: " + type));
    }

    private static List<String> sourceNames() {
        return compilation.generatedSourceFiles().stream()
                .map(file -> file.toUri().getPath().replaceAll(".*/(screens/catalog/.*)\\.java", "$1").replace('/', '.'))
                .toList();
    }

    private static JavaFileObject[] sources(String... names) {
        return Arrays.stream(names).map(name -> {
            try {
                var path = FIXTURES.resolve(name + ".java");
                return JavaFileObjects.forSourceString(FIXTURE_PACKAGE + "." + name,
                        Files.readString(path, StandardCharsets.UTF_8)
                                .replace("package be.appify.prefab.thymeleaf.fixture;", "package " + FIXTURE_PACKAGE + ";"));
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read fixture " + name, e);
            }
        }).toArray(JavaFileObject[]::new);
    }
}
