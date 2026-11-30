package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.thymeleaf.autoconfigure.ThymeleafAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.DefaultResourceLoader;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;

class PrefabThymeleafAutoConfigurationTest {
    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PrefabThymeleafAutoConfiguration.class));

    @Test
    void resolvesApplicationTemplatesBeforePrefabDefaultsInAnExplicitOrder() {
        runner.run(context -> {
            var application = context.getBean("prefabApplicationTemplateResolver", SpringResourceTemplateResolver.class);
            var defaults = context.getBean("prefabDefaultTemplateResolver", SpringResourceTemplateResolver.class);

            assertThat(application.getOrder()).isLessThan(defaults.getOrder());
            assertThat(application.getPrefix()).isEqualTo("classpath:/templates/");
            assertThat(defaults.getPrefix()).isEqualTo("classpath:/META-INF/prefab/thymeleaf/templates/");
        });
    }

    @Test
    void resolvesTheSelectedThemeBetweenTheApplicationAndTheDefaults() {
        runner.withPropertyValues("prefab.thymeleaf.theme=test-theme").run(context -> {
            var application = context.getBean("prefabApplicationTemplateResolver", SpringResourceTemplateResolver.class);
            var theme = context.getBean("prefabThemeTemplateResolver", SpringResourceTemplateResolver.class);
            var defaults = context.getBean("prefabDefaultTemplateResolver", SpringResourceTemplateResolver.class);

            assertThat(application.getOrder()).isLessThan(theme.getOrder());
            assertThat(theme.getOrder()).isLessThan(defaults.getOrder());
            assertThat(theme.getPrefix()).isEqualTo("classpath:/META-INF/prefab/themes/test-theme/templates/");
            assertThat(context.getBean(PrefabThemes.class).id()).isEqualTo("test-theme");
        });
    }

    @Test
    void usesTheBuiltInThemeUnlessConfigured() {
        runner.run(context -> assertThat(context.getBean(PrefabThemes.class).id()).isEqualTo("default"));
    }

    @Test
    void failsTheStartupNamingTheThemeWhenItIsUnknown() {
        runner.withPropertyValues("prefab.thymeleaf.theme=midnight").run(context -> assertThat(context)
                .hasFailed().getFailure().rootCause().hasMessageContaining("Unknown prefab.thymeleaf.theme 'midnight'"));
    }

    @Test
    void claimsOnlyTheLogicalNamesUnderPrefabSoTheApplicationsOwnTemplatesAreUnaffected() {
        runner.run(context -> {
            var resolver = context.getBean("prefabDefaultTemplateResolver", SpringResourceTemplateResolver.class);

            assertThat(resolver.getResolvablePatternSpec().matches("prefab/screens/list")).isTrue();
            assertThat(resolver.getResolvablePatternSpec().matches("home")).isFalse();
            assertThat(resolver.getCheckExistence()).isTrue();
        });
    }

    @Test
    void providesTheCollaboratorsOfTheGeneratedScreenControllers() {
        runner.run(context -> assertThat(context).hasSingleBean(ScreenViews.class)
                .hasSingleBean(ChildSections.class)
                .hasSingleBean(ScreenExceptionHandler.class));
    }

    @Test
    void providesTheShellAroundTheScreens() {
        runner.run(context -> assertThat(context).hasSingleBean(Navigation.class).hasSingleBean(Breadcrumbs.class)
                .hasSingleBean(PrefabShell.class).hasSingleBean(PrefabShellDialect.class)
                .hasSingleBean(LandingController.class));
    }

    @Test
    void springBootsTemplateEngineKnowsTheShellExpressionObject() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ThymeleafAutoConfiguration.class,
                        PrefabThymeleafAutoConfiguration.class))
                .run(context -> assertThat(context.getBean(SpringTemplateEngine.class).getDialects())
                        .anyMatch(PrefabShellDialect.class::isInstance));
    }

    @Test
    void servesNoLandingPageWhenTheApplicationMapsItsOwn() {
        runner.withPropertyValues("prefab.thymeleaf.landing=false")
                .run(context -> assertThat(context).doesNotHaveBean(LandingController.class));
    }

    @Test
    void bindsTheTitleAndTheNavigationSettings() {
        runner.withPropertyValues("prefab.thymeleaf.title=Shop", "prefab.thymeleaf.home-path=/start",
                        "prefab.thymeleaf.navigation.groups[0]=Catalog",
                        "prefab.thymeleaf.navigation.items.products.group=Catalog",
                        "prefab.thymeleaf.navigation.items.products.order=2",
                        "prefab.thymeleaf.navigation.items.orders.hidden=true")
                .run(context -> {
                    var properties = context.getBean(PrefabThymeleafProperties.class);

                    assertThat(properties.title()).isEqualTo("Shop");
                    assertThat(properties.homePath()).isEqualTo("/start");
                    assertThat(properties.navigation().groups()).containsExactly("Catalog");
                    assertThat(properties.navigation().items().get("products"))
                            .isEqualTo(new PrefabThymeleafProperties.Item("Catalog", 2, null, false));
                    assertThat(properties.navigation().items().get("orders").hidden()).isTrue();
                });
    }

    @Test
    void bindsTheThemeAndTheApplicationsStylesheets() {
        runner.withPropertyValues("prefab.thymeleaf.theme=test-theme", "prefab.thymeleaf.stylesheets[0]=/css/brand.css")
                .run(context -> {
                    var properties = context.getBean(PrefabThymeleafProperties.class);

                    assertThat(properties.theme()).isEqualTo("test-theme");
                    assertThat(properties.stylesheets()).containsExactly("/css/brand.css");
                });
        runner.run(context -> assertThat(context.getBean(PrefabThymeleafProperties.class).stylesheets()).isEmpty());
    }

    @Test
    void addsTheNavigationEntriesOfTheApplicationsOwnPages() {
        runner.withUserConfiguration(OwnPage.class).run(context -> assertThat(
                context.getBean(Navigation.class).groups("/ui")).flatExtracting(NavigationGroup::items)
                .extracting(NavigationItem::label).containsExactly("Reports"));
    }

    @Test
    void backsOffWhenTheApplicationDefinesItsOwnViewResolution() {
        runner.withUserConfiguration(OwnViews.class).run(context -> assertThat(context)
                .getBean(ScreenViews.class).isSameAs(context.getBean(OwnViews.class).views));
    }

    @Configuration(proxyBeanMethods = false)
    static class OwnPage {
        @Bean
        NavigationContributor reports() {
            return () -> List.of(NavigationEntry.of("reports", "Reports", "/ui/reports"));
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class OwnViews {
        private final ScreenViews views = new ScreenViews(new DefaultResourceLoader());

        @Bean
        ScreenViews ownViews() {
            return views;
        }
    }
}
