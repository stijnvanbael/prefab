package be.appify.prefab.test.conformance;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtensionContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EventConformanceConditionsTest {
    @Test
    void detectsAnApplicationInAParentPackage() {
        var context = contextFor(conditionfixture.withapplication.events.EventTest.class);

        assertThat(EventConformanceConditions.hasApplication(context)).isTrue();
        assertThat(EventConformanceConditions.hasNoApplication(context)).isFalse();
    }

    @Test
    void selectsStandaloneChecksWhenNoApplicationIsFound() {
        var context = contextFor(conditionfixture.withoutapplication.events.EventTest.class);

        assertThat(EventConformanceConditions.hasApplication(context)).isFalse();
        assertThat(EventConformanceConditions.hasNoApplication(context)).isTrue();
    }

    @Test
    void reportsAmbiguousApplicationsInsteadOfSelectingAStandaloneTest() {
        var context = contextFor(conditionfixture.multipleapplications.events.EventTest.class);

        assertThatThrownBy(() -> EventConformanceConditions.hasApplication(context))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Found multiple @SpringBootConfiguration annotated classes");
        assertThatThrownBy(() -> EventConformanceConditions.hasNoApplication(context))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Found multiple @SpringBootConfiguration annotated classes");
    }

    private static ExtensionContext contextFor(Class<?> testClass) {
        var context = mock(ExtensionContext.class);
        when(context.getRequiredTestClass()).thenAnswer(invocation -> testClass);
        return context;
    }
}
