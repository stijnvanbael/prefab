package be.appify.prefab.core.diagnostics;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;

import static org.assertj.core.api.Assertions.assertThat;

class FailureAnalyzersTest {

    @Test
    void keepsTheOriginalExceptionAsCauseOfTheAnalysis() {
        var missingBean = new NoSuchBeanDefinitionException(Long.class);
        var failure = new BeanCreationException("Error creating bean", missingBean);

        var analysis = analyzerOfLong().analyze(failure);

        assertThat(analysis).isNotNull();
        assertThat(analysis.getCause()).isSameAs(failure);
    }

    @Test
    void leavesUnknownMissingBeansToSpringBoot() {
        var failure = new NoSuchBeanDefinitionException(String.class);

        assertThat(analyzerOfLong().analyze(failure)).isNull();
    }

    @Test
    void reportsDescriptionAndActionOfAConfigurationException() {
        var failure = new PrefabConfigurationException("Something is wrong.", "Fix it.");

        var analysis = new PrefabConfigurationFailureAnalyzer().analyze(failure);

        assertThat(analysis).isNotNull();
        assertThat(analysis.getDescription()).isEqualTo("Something is wrong.");
        assertThat(analysis.getAction()).isEqualTo("Fix it.");
        assertThat(analysis.getCause()).isSameAs(failure);
    }

    private static MissingBeanFailureAnalyzer analyzerOfLong() {
        return new MissingBeanFailureAnalyzer(Map.of("java.lang.Long", new FailureReport("A long is missing.", "Add one."))) {
        };
    }
}
