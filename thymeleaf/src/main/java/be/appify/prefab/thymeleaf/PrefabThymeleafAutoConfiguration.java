package be.appify.prefab.thymeleaf;

import jakarta.validation.Validator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ResourceLoader;
import org.springframework.web.servlet.DispatcherServlet;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;
import org.thymeleaf.templatemode.TemplateMode;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Configures the Thymeleaf frontend: the template resolvers, the theme, the screen view names, the child section registry that the
 * generated screen controllers use and the shell around the screens: navigation, breadcrumbs and the landing page.
 *
 * <p>Templates are resolved explicitly, not by classpath order: an application's {@code templates/prefab/**} comes
 * first, the selected theme's {@code META-INF/prefab/themes/<id>/templates/prefab/**} second and Prefab's shared
 * templates under {@code META-INF/prefab/thymeleaf/templates/prefab/**} last. Only logical names under {@code prefab/}
 * are claimed, so the application's own templates are unaffected.
 */
@AutoConfiguration
@ConditionalOnClass({SpringTemplateEngine.class, DispatcherServlet.class})
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties(PrefabThymeleafProperties.class)
public class PrefabThymeleafAutoConfiguration {
    static final int APPLICATION_ORDER = 10;
    static final int THEME_ORDER = 15;
    static final int DEFAULTS_ORDER = 20;
    private static final Set<String> PREFAB_TEMPLATES = Set.of("prefab/*");

    /**
     * The resolver for templates of the application, which replace Prefab's.
     *
     * @param context the application context that loads the templates
     * @return the resolver
     */
    @Bean
    SpringResourceTemplateResolver prefabApplicationTemplateResolver(ApplicationContext context) {
        return resolver(context, ScreenTemplateLocations.APPLICATION, APPLICATION_ORDER);
    }

    /**
     * The selected theme; fails the startup when the theme is unknown or two jars define the same id.
     *
     * @param context    the application context that scans the classpath
     * @param properties the configured theme id
     * @return the theme
     */
    @Bean
    @ConditionalOnMissingBean
    PrefabThemes prefabThemes(ApplicationContext context, PrefabThymeleafProperties properties) {
        return PrefabThemes.select(context, properties.theme());
    }

    /**
     * Serves the static files of the theme.
     *
     * @param theme the selected theme
     * @return the resource handler configuration
     */
    @Bean
    PrefabThemeResources prefabThemeResources(PrefabThemes theme) {
        return new PrefabThemeResources(theme);
    }

    /**
     * The resolver for the templates of the selected theme, which replace Prefab's but not the application's.
     *
     * @param context the application context that loads the templates
     * @param theme   the selected theme
     * @return the resolver
     */
    @Bean
    SpringResourceTemplateResolver prefabThemeTemplateResolver(ApplicationContext context, PrefabThemes theme) {
        return resolver(context, theme.templateLocation(), THEME_ORDER);
    }

    /**
     * The resolver for Prefab's shared pages, fragments and widgets.
     *
     * @param context the application context that loads the templates
     * @return the resolver
     */
    @Bean
    SpringResourceTemplateResolver prefabDefaultTemplateResolver(ApplicationContext context) {
        return resolver(context, ScreenTemplateLocations.DEFAULTS, DEFAULTS_ORDER);
    }

    /**
     * Resolves which template renders a screen.
     *
     * @param resources the loader of the application's resources
     * @param theme     the selected theme, whose templates can replace one screen of a type
     * @return the resolver
     */
    @Bean
    @ConditionalOnMissingBean
    ScreenViews screenViews(ResourceLoader resources, PrefabThemes theme) {
        return new ScreenViews(resources, List.of(ScreenTemplateLocations.APPLICATION, theme.templateLocation()));
    }

    /**
     * Resolves named fragment and field widget overrides in the same order as screen pages.
     */
    @Bean
    @ConditionalOnMissingBean
    TemplateOverrides templateOverrides(ResourceLoader resources, PrefabThemes theme) {
        return new TemplateOverrides(resources, List.of(ScreenTemplateLocations.APPLICATION, theme.templateLocation()));
    }

    /**
     * Fails startup when an application or theme contains a stale generated-screen override.
     */
    @Bean
    SmartInitializingSingleton prefabTemplateOverrideValidation(
            ObjectProvider<ScreenTemplateProvider> providers,
            TemplateOverrides overrides
    ) {
        return () -> {
            var manifests = providers.orderedStream().map(ScreenTemplateProvider::templateManifest).toList();
            if (!manifests.isEmpty()) {
                overrides.validate(manifests);
            }
        };
    }

    /**
     * Collects the child lists of a parent's detail screen.
     *
     * @param providers the generated screen controllers of all child aggregates
     * @return the registry
     */
    @Bean
    @ConditionalOnMissingBean
    ChildSections childSections(ObjectProvider<ChildSectionProvider> providers) {
        return new ChildSections(() -> providers.orderedStream().toList());
    }

    /**
     * Collects the choices of reference inputs from the generated screen controllers of the referenced aggregates.
     *
     * @param providers the generated screen controllers of all aggregates
     * @return the registry
     */
    @Bean
    @ConditionalOnMissingBean
    ReferenceChoices referenceChoices(ObjectProvider<ReferenceChoiceProvider> providers) {
        return new ReferenceChoices(() -> providers.orderedStream().toList());
    }

    /**
     * Creates the forms of the generated screen controllers.
     *
     * @param views     resolves the form template of a screen
     * @param choices   offers the aggregates a reference input can choose from
     * @param validator validates the submitted request records, when Bean Validation is available
     * @return the factory
     */
    @Bean
    @ConditionalOnMissingBean
    Forms forms(ScreenViews views, ReferenceChoices choices, ObjectProvider<Validator> validator) {
        return new Forms(views, choices, Optional.ofNullable(validator.getIfUnique()));
    }

    /**
     * Renders failures of the screen controllers as error screens.
     *
     * @param views resolves the error template
     * @return the handler
     */
    @Bean
    @ConditionalOnMissingBean
    ScreenExceptionHandler screenExceptionHandler(ScreenViews views) {
        return new ScreenExceptionHandler(views);
    }

    /**
     * Collects the navigation links of the generated screens and of the application's own pages.
     *
     * @param contributors the generated screen controllers and the application's contributors
     * @param properties   the configured order, grouping and visibility
     * @return the navigation
     */
    @Bean
    @ConditionalOnMissingBean
    Navigation navigation(ObjectProvider<NavigationContributor> contributors, PrefabThymeleafProperties properties) {
        return new Navigation(() -> contributors.orderedStream().toList(), properties.navigation());
    }

    /**
     * Builds the breadcrumbs of a page from the routes of the generated screens.
     *
     * @param routes     the generated screen controllers
     * @param navigation names the application's own pages
     * @param properties the configured home path
     * @return the breadcrumb builder
     */
    @Bean
    @ConditionalOnMissingBean
    Breadcrumbs breadcrumbs(
            ObjectProvider<ScreenRouteProvider> routes,
            Navigation navigation,
            PrefabThymeleafProperties properties,
            ObjectProvider<ScreenAuthorization> authorization
    ) {
        return new Breadcrumbs(
                () -> routes.orderedStream().map(ScreenRouteProvider::route).toList(), navigation,
                properties.homePath(), authorization.getIfAvailable(ScreenAuthorization::allowAll));
    }

    /**
     * What the shared layout shows around every page.
     *
     * @param properties  the configured title and home path
     * @param navigation  the navigation links
     * @param breadcrumbs the breadcrumb builder
     * @param theme       the selected theme
     * @return the shell
     */
    @Bean
    @ConditionalOnMissingBean
    PrefabShell prefabShell(
            PrefabThymeleafProperties properties,
            Navigation navigation,
            Breadcrumbs breadcrumbs,
            PrefabThemes theme,
            TemplateOverrides overrides
    ) {
        return new PrefabShell(properties, navigation, breadcrumbs, theme, overrides);
    }

    /**
     * Makes the shell available to templates as {@code #prefab}; Spring Boot adds it to its template engine.
     *
     * @param shell the shell
     * @return the dialect
     */
    @Bean
    @ConditionalOnMissingBean
    PrefabShellDialect prefabShellDialect(PrefabShell shell) {
        return new PrefabShellDialect(shell);
    }

    /**
     * Serves the landing page.
     *
     * @param navigation the links the page shows
     * @param properties the configured title
     * @param views      resolves the landing template
     * @return the controller
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "prefab.thymeleaf", name = "landing", havingValue = "true", matchIfMissing = true)
    LandingController landingController(Navigation navigation, PrefabThymeleafProperties properties, ScreenViews views) {
        return new LandingController(navigation, properties, views);
    }

    static SpringResourceTemplateResolver resolver(ApplicationContext context, String prefix, int order) {
        var resolver = new SpringResourceTemplateResolver();
        resolver.setApplicationContext(context);
        resolver.setPrefix(prefix);
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setResolvablePatterns(PREFAB_TEMPLATES);
        resolver.setCheckExistence(true);
        resolver.setOrder(order);
        return resolver;
    }
}
