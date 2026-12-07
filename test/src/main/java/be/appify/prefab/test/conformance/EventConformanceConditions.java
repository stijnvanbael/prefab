package be.appify.prefab.test.conformance;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.test.context.AnnotatedClassFinder;

/**
 * Selects application-wiring or standalone event checks using Spring Boot's configuration search.
 */
@GeneratedCodeSupport
public final class EventConformanceConditions {
    private EventConformanceConditions() {
    }

    /**
     * Checks whether Spring Boot can find an application for the generated test.
     *
     * @param context the JUnit context
     * @return whether an application configuration exists
     */
    public static boolean hasApplication(ExtensionContext context) {
        return new AnnotatedClassFinder(SpringBootConfiguration.class).findFromClass(context.getRequiredTestClass())
                != null;
    }

    /**
     * Checks whether the generated test has no discoverable application.
     *
     * @param context the JUnit context
     * @return whether no application configuration exists
     */
    public static boolean hasNoApplication(ExtensionContext context) {
        return !hasApplication(context);
    }
}
