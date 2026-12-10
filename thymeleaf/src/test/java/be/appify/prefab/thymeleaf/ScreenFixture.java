package be.appify.prefab.thymeleaf;

import be.appify.prefab.thymeleaf.fixture.application.ArticleService;
import be.appify.prefab.thymeleaf.fixture.application.BookingService;
import be.appify.prefab.thymeleaf.fixture.application.CategoryEditorService;
import be.appify.prefab.thymeleaf.fixture.application.CategoryFormService;
import be.appify.prefab.thymeleaf.fixture.application.CategoryQuery;
import be.appify.prefab.thymeleaf.fixture.application.CategoryService;
import be.appify.prefab.thymeleaf.fixture.application.ProductService;
import be.appify.prefab.thymeleaf.fixture.application.ProductSummaryService;
import be.appify.prefab.thymeleaf.fixture.application.ProductVariantService;
import be.appify.prefab.thymeleaf.fixture.infrastructure.thymeleaf.ArticleScreenController;
import be.appify.prefab.thymeleaf.fixture.infrastructure.thymeleaf.BookingScreenController;
import be.appify.prefab.thymeleaf.fixture.infrastructure.thymeleaf.CategoryEditorScreenController;
import be.appify.prefab.thymeleaf.fixture.infrastructure.thymeleaf.CategoryFormScreenController;
import be.appify.prefab.thymeleaf.fixture.infrastructure.thymeleaf.CategoryScreenController;
import be.appify.prefab.thymeleaf.fixture.infrastructure.thymeleaf.ProductScreenController;
import be.appify.prefab.thymeleaf.fixture.infrastructure.thymeleaf.ProductSummaryScreenController;
import be.appify.prefab.thymeleaf.fixture.infrastructure.thymeleaf.ProductVariantScreenController;
import jakarta.validation.Validation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.data.domain.PageImpl;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;

/**
 * Wires the generated screen controllers of the test fixtures to mocked generated services and the real template
 * engine, exactly as {@link PrefabThymeleafAutoConfiguration} configures it.
 */
final class ScreenFixture {
    final ProductService products = Mockito.mock(ProductService.class);
    final ProductVariantService variants = Mockito.mock(ProductVariantService.class);
    final CategoryService categories = Mockito.mock(CategoryService.class);
    final CategoryFormService categoryForms = Mockito.mock(CategoryFormService.class);
    final CategoryEditorService categoryEditor = Mockito.mock(CategoryEditorService.class);
    final BookingService bookings = Mockito.mock(BookingService.class);
    final ArticleService articles = Mockito.mock(ArticleService.class);
    final ProductSummaryService summaries = Mockito.mock(ProductSummaryService.class);
    final MockMvc mvc;
    final ScreenViews views;
    final SpringTemplateEngine engine;
    final PrefabShell shell;

    ScreenFixture() {
        this(ScreenAuthorization.allowAll());
    }

    ScreenFixture(ScreenAuthorization authorization) {
        this(authorization, new PrefabThymeleafProperties(
                "Application", "/ui", "default", List.of(), true, new PrefabThymeleafProperties.Navigation(List.of(), Map.of())),
                PrefabThemes.builtIn());
    }

    ScreenFixture(PrefabThymeleafProperties properties, NavigationContributor... contributors) {
        this(ScreenAuthorization.allowAll(), properties, PrefabThemes.builtIn(), contributors);
    }

    ScreenFixture(PrefabThymeleafProperties properties, PrefabThemes theme, NavigationContributor... contributors) {
        this(ScreenAuthorization.allowAll(), properties, theme, contributors);
    }

    private ScreenFixture(
            ScreenAuthorization authorization,
            PrefabThymeleafProperties properties,
            PrefabThemes theme,
            NavigationContributor... contributors
    ) {
        // An unstubbed mock returns null, which the controller turns into an unexpected failure and a logged error page.
        Mockito.when(categories.getList(ArgumentMatchers.any(CategoryQuery.class))).thenReturn(new PageImpl<>(List.of()));
        var context = new GenericWebApplicationContext(new MockServletContext());
        context.refresh();
        engine = new SpringTemplateEngine();
        engine.addTemplateResolver(PrefabThymeleafAutoConfiguration.resolver(
                context, ScreenTemplateLocations.APPLICATION, PrefabThymeleafAutoConfiguration.APPLICATION_ORDER));
        engine.addTemplateResolver(PrefabThymeleafAutoConfiguration.resolver(
                context, theme.templateLocation(), PrefabThymeleafAutoConfiguration.THEME_ORDER));
        engine.addTemplateResolver(PrefabThymeleafAutoConfiguration.resolver(
                context, ScreenTemplateLocations.DEFAULTS, PrefabThymeleafAutoConfiguration.DEFAULTS_ORDER));
        views = new ScreenViews(context, List.of(ScreenTemplateLocations.APPLICATION, theme.templateLocation()));
        var beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerSingleton("screenAuthorization", authorization);
        var authorizations = beanFactory.getBeanProvider(ScreenAuthorization.class);
        var categoryScreens = new CategoryScreenController(categories, views, authorizations,
                new ChildSections(List::of), null);
        var choices = new ReferenceChoices(() -> List.of(categoryScreens));
        var forms = new Forms(views, choices, Optional.of(Validation.buildDefaultValidatorFactory().getValidator()));
        var variantScreens = new ProductVariantScreenController(variants, views, authorizations,
                new ChildSections(List::of), forms);
        var children = new ChildSections(() -> List.of(variantScreens));
        var screenControllers = List.of(
                new ProductScreenController(products, views, authorizations, children, forms),
                new ProductVariantScreenController(variants, views, authorizations, children, forms),
                new CategoryScreenController(categories, views, authorizations, children, forms),
                new ArticleScreenController(articles, views, authorizations, children, forms),
                new BookingScreenController(bookings, views, authorizations, children, forms),
                new CategoryFormScreenController(categoryForms, views, authorizations, forms),
                new CategoryEditorScreenController(categoryEditor, views, authorizations, forms),
                new ProductSummaryScreenController(summaries, views, authorizations, children));
        var reports = new ReportsPage();
        var navigation = new Navigation(() -> {
            var all = new ArrayList<NavigationContributor>();
            screenControllers.stream().filter(NavigationContributor.class::isInstance)
                    .map(NavigationContributor.class::cast).forEach(all::add);
            all.add(reports);
            all.addAll(List.of(contributors));
            return all;
        }, properties.navigation());
        var breadcrumbs = new Breadcrumbs(() -> screenControllers.stream().map(ScreenRouteProvider::route).toList(),
                navigation, properties.homePath());
        shell = new PrefabShell(properties, navigation, breadcrumbs, theme,
                new TemplateOverrides(context, List.of(ScreenTemplateLocations.APPLICATION, theme.templateLocation())));
        engine.addDialect(new PrefabShellDialect(shell));
        var resolver = new ThymeleafViewResolver();
        resolver.setTemplateEngine(engine);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setContentType("text/html;charset=UTF-8");
        mvc = MockMvcBuilders.standaloneSetup(Stream.concat(screenControllers.stream(),
                                Stream.of(new LandingController(navigation, properties, views), reports)).toArray())
                .setControllerAdvice(new ScreenExceptionHandler(views))
                .setViewResolvers(resolver)
                .build();
    }
}
