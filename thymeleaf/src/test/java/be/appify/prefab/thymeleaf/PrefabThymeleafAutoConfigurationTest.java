package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.DefaultResourceLoader;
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
    void backsOffWhenTheApplicationDefinesItsOwnViewResolution() {
        runner.withUserConfiguration(OwnViews.class).run(context -> assertThat(context)
                .getBean(ScreenViews.class).isSameAs(context.getBean(OwnViews.class).views));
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
