package be.appify.prefab.processor.thymeleaf;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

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
                .compile(sources(
                        "Category", "Product", "ProductVariant", "Article", "ProductSummary", "Booking",
                        "CategoryEditor"));
    }

    @Test
    void displayFieldSuggestsTheClosestTextComponent() {
        var result = compileDisplayField("titel");

        assertThat(result).failed();
        assertThat(result).hadErrorContaining(
                "@DisplayField must name a text component of the aggregate: titel. Did you mean 'title'?");
    }

    @Test
    void displayFieldListsTheTextComponentsWhenNoneIsClose() {
        var result = compileDisplayField("heading");

        assertThat(result).failed();
        assertThat(result).hadErrorContaining(
                "@DisplayField must name a text component of the aggregate: heading. Valid names: 'title'.");
    }

    private static Compilation compileDisplayField(String displayField) {
        return javac().withProcessors(new PrefabProcessor()).compile(JavaFileObjects.forSourceString(
                "screens.display.Note", """
                        package screens.display;

                        import be.appify.prefab.core.annotations.Aggregate;
                        import be.appify.prefab.core.annotations.DisplayField;
                        import be.appify.prefab.core.annotations.operation.Create;
                        import be.appify.prefab.core.annotations.operation.GetById;
                        import be.appify.prefab.core.annotations.operation.GetList;
                        import be.appify.prefab.core.annotations.operation.Security;
                        import be.appify.prefab.core.service.Reference;
                        import org.springframework.data.annotation.Id;
                        import org.springframework.data.annotation.Version;

                        @Aggregate
                        @DisplayField("%s")
                        @GetById(security = @Security(publicAccess = true))
                        @GetList(security = @Security(publicAccess = true))
                        public record Note(@Id Reference<Note> id, @Version long version, String title, int rank) {
                            @Create(security = @Security(publicAccess = true))
                            public Note(String title, int rank) {
                                this(Reference.create(), 0L, title, rank);
                            }
                        }
                        """.formatted(displayField)));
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
        assertThat(source).contains("ScreenColumn.of(\"name\", true).withScreen(SCREEN)")
                .contains("ScreenColumn.of(\"price\", true).withScreen(SCREEN)")
                .contains("ScreenColumn.of(\"category\", false).withScreen(SCREEN)");
        assertThat(source).doesNotContain("ScreenColumn.of(\"id\"").doesNotContain("ScreenColumn.of(\"version\"")
                .doesNotContain("ScreenColumn.of(\"image\"");
    }

    @Test
    void everyFilterBecomesAnInputBoundToItsQueryParameter() {
        var source = sourceOf(SCREENS + "ProductScreenController");
        assertThat(source).contains("ScreenFilter.of(\"query\", Filter.Operator.FULL_TEXT, FilterWidget.SEARCH)"
                        + ".withScreen(SCREEN)")
                .contains("ScreenFilter.of(\"brand\", Filter.Operator.EQUAL, FilterWidget.TEXT).withScreen(SCREEN)")
                .contains("ScreenFilter.of(\"priceGreaterThanOrEqual\", Filter.Operator.GREATER_THAN_OR_EQUAL, "
                        + "FilterWidget.NUMBER).withScreen(SCREEN)")
                .contains("ScreenFilter.of(\"priceLessThanOrEqual\", Filter.Operator.LESS_THAN_OR_EQUAL, "
                        + "FilterWidget.NUMBER).withScreen(SCREEN)");
        assertThat(source).contains("request.query(Screens.blankToNull(queryFilter))")
                .contains("request.priceGreaterThanOrEqual(priceGreaterThanOrEqualFilter)");
    }

    @Test
    void offersAnInputForEveryFilterOperator() {
        var source = sourceOf(SCREENS + "ArticleScreenController");
        List.of(
                        "CONTAINS", "STARTS_WITH", "ENDS_WITH", "MATCHES_REGEX", "EQUAL", "GREATER_THAN", "LESS_THAN",
                        "GREATER_THAN_OR_EQUAL", "LESS_THAN_OR_EQUAL")
                .forEach(operator -> assertThat(source).contains("Filter.Operator." + operator));
        assertThat(source).contains("FilterWidget.SELECT).withScreen(SCREEN).withOptions(Article.Status.class)")
                .contains("FilterWidget.BOOLEAN").contains("FilterWidget.DATE");
    }

    @Test
    void detailLinksReferencesToTheirScreensAndOffersTheDownload() {
        var source = sourceOf(SCREENS + "ProductScreenController");
        assertThat(source).contains("ScreenField.reference(\"category\", item.category(), "
                        + "canAccess(\"permitAll()\") ? \"/ui/categories\" : null)")
                .contains("ScreenField.binary(\"image\", item.image(), canAccess("
                        + "\"(isAuthenticated()) and (hasRole('CATALOG_READER'))\") ? "
                        + "Screens.child(Screens.child(base, id), \"image\") : null)");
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
        assertThat(source).contains("ChildSectionProvider").contains("\"screens.catalog.Product\"");
        var parent = sourceOf(SCREENS + "ProductScreenController");
        assertThat(parent).contains("children.sectionsOf(SCREEN, id)");
    }

    @Test
    void topLevelAggregatesAndViewsContributeANavigationLinkToTheirList() {
        assertThat(sourceOf(SCREENS + "ProductScreenController")).contains("NavigationContributor")
                .contains("public List<NavigationEntry> entries()")
                .contains("canAccess(\"hasRole('CATALOG_READER')\")")
                .contains("List.of(NavigationEntry.of(\"products\", \"Products\", ROUTE))");
        assertThat(sourceOf(SCREENS + "ProductSummaryScreenController"))
                .contains("NavigationEntry.of(\"product-summaries\", \"Product summaries\", ROUTE)");
    }

    @Test
    void aChildHasNoNavigationLinkBecauseItsListNeedsAParent() {
        assertThat(sourceOf(SCREENS + "ProductVariantScreenController")).doesNotContain("NavigationContributor");
    }

    @Test
    void everyScreenTellsTheShellWhereItLivesSoTheBreadcrumbsFollowTheParentPath() {
        assertThat(sourceOf(SCREENS + "ProductVariantScreenController")).contains("ScreenRouteProvider")
                .contains("return new ScreenRoute(ROUTE, \"Product variant\", \"Product variants\", true, true, "
                        + "\"permitAll()\", \"permitAll()\")");
        assertThat(sourceOf(SCREENS + "ProductScreenController"))
                .contains("return new ScreenRoute(ROUTE, \"Product\", \"Products\", true, true, "
                        + "\"hasRole('CATALOG_READER')\", \"hasRole('CATALOG_READER')\")");
    }

    @Test
    void viewsGetScreensOfTheirOwn() {
        var source = sourceOf(SCREENS + "ProductSummaryScreenController");
        assertThat(source).contains("/ui/product-summaries");
        assertThat(source).contains("service.getList(PageRequest.of(state.page(), state.size()), principal");
        assertThat(source).contains("service.getById(id, principal)");
        assertThat(source).contains("ScreenField.reference(\"product\", item.product(), "
                + "canAccess(\"hasRole('CATALOG_READER')\") ? \"/ui/products\" : null)");
    }

    @Test
    void createUpdateActionAndDeleteBecomeFormHandlersOfTheAggregate() {
        var source = sourceOf(SCREENS + "ProductScreenController");
        assertThat(source).contains("@GetMapping(path = \"/new\")", "@PostMapping(path = \"/new\")")
                .contains("showRename", "@PostMapping(path = \"/{id}/rename\")", "submitReprice")
                .contains("runClearNote", "@PostMapping(path = \"/{id}/clear-note\")")
                .contains("confirmDelete", "@GetMapping(path = \"/{id}/delete\")", "runDelete");
        assertThat(source).contains("FormDefinition.of(CreateProductRequest.class, \"New product\", \"Create\")")
                .contains(".withHelp(\"name\", \"The name shown in the catalog\")")
                .contains(".withReference(\"category\", \"screens.catalog.Category\")");
    }

    @Test
    void theConstraintsOfAFileComeFromTheOperationBecauseTheRequestRecordHasNone() {
        var source = sourceOf(SCREENS + "ProductScreenController");
        assertThat(source).contains(".withUpload(\"image\", true, 1024L, \"image/png\", \"image/jpeg\")");
    }

    @Test
    void anUpdateFormIsPrefilledOnlyFromTheFieldsAScreenMayShow() {
        var source = sourceOf(SCREENS + "ProductScreenController");
        assertThat(source).contains("FormValues.prefill(item, ProductRenameRequest.class, READABLE)");
        assertThat(source).contains("READABLE = Set.of(\"id\", \"version\", \"name\", \"brand\", \"category\", \"price\", "
                + "\"image\")");
    }

    @Test
    void aggregatesWithAListOfferTheirInstancesAsTheChoicesOfAReference() {
        assertThat(sourceOf(SCREENS + "CategoryScreenController")).contains("ReferenceChoiceProvider")
                .contains("public List<FormOption> choices(int limit)").contains("Screens.label(item.name(), id)");
        assertThat(sourceOf(SCREENS + "ProductVariantScreenController")).doesNotContain("ReferenceChoiceProvider");
    }

    @Test
    void displayMetadataOrdersAndHidesScreenFieldsWithoutChangingFormsOrRestModels() {
        var source = sourceOf(SCREENS + "BookingScreenController");
        assertThat(source).contains("ScreenColumn.of(\"email\", true).withScreen(SCREEN)")
                .contains("ScreenColumn.of(\"guest\", true).withScreen(SCREEN)")
                .contains("Screens.label(item.guest(), id)")
                .doesNotContain("ScreenField.dateTime(\"checkIn\"");
        assertThat(source.indexOf("ScreenColumn.of(\"email\""))
                .isLessThan(source.indexOf("ScreenColumn.of(\"guest\""));
    }

    @Test
    void childAggregatesCreateUnderTheirParent() {
        var source = sourceOf(SCREENS + "ProductVariantScreenController");
        assertThat(source).contains("service.create(productId, request)")
                .contains("FormOutcome.redirect(Screens.child(base, created)");
    }

    @Test
    void aViewCommandsTypeGetsFormsAtItsOwnRouteAndRedirectsToTheAggregate() {
        var source = sourceOf(SCREENS + "CategoryEditorScreenController");
        assertThat(source).contains("/ui/category-editors", "@PostMapping(path = \"/{id}/rename\")")
                .contains("service.rename(id, request)", "FormOutcome.redirect(Screens.child(\"/ui/categories\", id)")
                .contains("service.remove(id)");
    }

    @Test
    void requiresTheReadAccessOfAnItemToPrefillItsUpdateForm() {
        assertThat(FormHandlers.both("hasRole('ADMIN')", "hasAuthority('READ')"))
                .isEqualTo("(hasRole('ADMIN')) and (hasAuthority('READ'))");
        assertThat(FormHandlers.both("hasRole('ADMIN')", "permitAll()")).isEqualTo("hasRole('ADMIN')");
        assertThat(FormHandlers.both("permitAll()", "hasAuthority('READ')")).isEqualTo("hasAuthority('READ')");
        assertThat(FormHandlers.both("isAuthenticated()", "isAuthenticated()")).isEqualTo("isAuthenticated()");
    }

    @Test
    void generatedLinksAndActionsUseTheirTargetOperationAccessRules() {
        var source = sourceOf(SCREENS + "ProductScreenController");
        assertThat(source).contains("canAccess(\"hasRole('CATALOG_READER')\") ? Screens.child(base, id) : null")
                .contains("canAccess(\"hasRole('CATALOG_WRITER')\")")
                .contains("canAccess(\"(hasRole('PRICE_EDITOR')) and (hasRole('CATALOG_READER'))\")")
                .contains("authorization = authorizations.getIfAvailable(ScreenAuthorization::allowAll)");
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
                .contains("`GET /ui/products/{productId}/product-variants/{id}` (detail)")
                .contains("`GET`, `POST /ui/products/new` (create form)")
                .contains("`GET`, `POST /ui/products/{id}/rename` (update form)")
                .contains("`POST /ui/products/{id}/clear-note` (action)")
                .contains("`GET`, `POST /ui/products/{id}/delete` (delete confirmation)")
                .contains(
                        "### Navigation and shell", "`GET /ui` is the landing page", "NavigationContributor",
                        "prefab.thymeleaf.navigation.items.<plural>")
                .contains(
                        "Generated screen handlers enforce each operation's `@Security`",
                        "generated service, which remains responsible for tenant and owner scoping",
                        "CSRF-protected forms; the stateless bearer-token API chain is unchanged")
                .contains(
                        "### Customize generated screen templates", "widgets/fields/<type>/<field-path>.html",
                        "Startup reports stale page, fragment and field/type paths");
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
                return JavaFileObjects.forSourceString(
                        FIXTURE_PACKAGE + "." + name,
                        Files.readString(path, StandardCharsets.UTF_8)
                                .replace("package be.appify.prefab.thymeleaf.fixture;", "package " + FIXTURE_PACKAGE + ";"));
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read fixture " + name, e);
            }
        }).toArray(JavaFileObject[]::new);
    }
}
