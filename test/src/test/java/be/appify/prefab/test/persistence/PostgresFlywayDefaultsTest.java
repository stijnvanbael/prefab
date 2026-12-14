package be.appify.prefab.test.persistence;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.DynamicPropertyRegistry;

import static org.assertj.core.api.Assertions.assertThat;

class PostgresFlywayDefaultsTest {

    private final Map<String, Supplier<Object>> registered = new HashMap<>();
    private final DynamicPropertyRegistry registry = registered::put;

    @Test
    @DisplayName("allowFlywayClean_givenNoApplicationValue_allowsCleaningThePrefabContainer")
    void allowFlywayClean_givenNoApplicationValue_allowsCleaningThePrefabContainer() {
        PostgresTestAutoConfiguration.allowFlywayClean(new MockEnvironment(), registry);

        assertThat(registered).containsOnlyKeys("spring.flyway.clean-disabled");
        assertThat(registered.get("spring.flyway.clean-disabled").get()).isEqualTo(false);
    }

    @Test
    @DisplayName("allowFlywayClean_givenApplicationValue_keepsTheApplicationValue")
    void allowFlywayClean_givenApplicationValue_keepsTheApplicationValue() {
        var environment = new MockEnvironment().withProperty("spring.flyway.clean-disabled", "true");

        PostgresTestAutoConfiguration.allowFlywayClean(environment, registry);

        assertThat(registered).isEmpty();
    }
}
