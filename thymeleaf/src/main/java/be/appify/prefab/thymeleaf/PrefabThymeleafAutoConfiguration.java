package be.appify.prefab.thymeleaf;

import jakarta.validation.Validator;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ResourceLoader;
import org.springframework.web.servlet.DispatcherServlet;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;
import org.thymeleaf.templatemode.TemplateMode;

/**
 * Configures the Thymeleaf frontend: the template resolvers, the screen view names and the child section registry
 * that the generated screen controllers use.
 *
 * <p>Templates are resolved explicitly, not by classpath order: an application's {@code templates/prefab/**} comes
 * first and Prefab's shared templates under {@code META-INF/prefab/thymeleaf/templates/prefab/**} follow. Only logical
 * names under {@code prefab/} are claimed, so the application's own templates are unaffected.
 */
@AutoConfiguration
@ConditionalOnClass({SpringTemplateEngine.class, DispatcherServlet.class})
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class PrefabThymeleafAutoConfiguration {
    static final int APPLICATION_ORDER = 10;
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
     * @return the resolver
     */
    @Bean
    @ConditionalOnMissingBean
    ScreenViews screenViews(ResourceLoader resources) {
        return new ScreenViews(resources);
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
