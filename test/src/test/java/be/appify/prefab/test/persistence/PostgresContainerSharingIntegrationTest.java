package be.appify.prefab.test.persistence;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Two Spring contexts held by the test context cache must share one Postgres container, whether or not
 * Testcontainers reuse is enabled. Without reuse, the second context used to create a container with the name of
 * the first one, and Docker answered 409 (TASK-404).
 */
class PostgresContainerSharingIntegrationTest {
    private static final String REUSE_PROPERTY = "testcontainers.reuse.enable";

    private final PostgresTestAutoConfiguration configuration = new PostgresTestAutoConfiguration();
    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("prefab.test.postgres.container-name", "prefab_postgres_sharing_" + UUID.randomUUID());
    private String originalReuse;
    private PostgreSQLContainer container;

    @BeforeEach
    void rememberReuseSetting() {
        originalReuse = TestcontainersConfiguration.getInstance().getUserProperty(REUSE_PROPERTY, null);
    }

    @AfterEach
    void restoreReuseSettingAndStopContainer() {
        TestcontainersConfiguration.getInstance().updateUserConfig(REUSE_PROPERTY, String.valueOf(originalReuse));
        if (container != null) {
            container.stop();
        }
    }

    @Test
    @DisplayName("postgresContainer_givenTwoContextsWithReuseDisabled_sharesOneRunningContainer")
    void postgresContainer_givenTwoContextsWithReuseDisabled_sharesOneRunningContainer() {
        TestcontainersConfiguration.getInstance().updateUserConfig(REUSE_PROPERTY, "false");

        container = configuration.postgresContainer(environment);
        var second = configuration.postgresContainer(environment);

        assertThat(second).isSameAs(container);
        assertThat(second.isRunning()).isTrue();
    }

    @Test
    @DisplayName("postgresContainer_givenTwoContextsWithReuseEnabled_sharesOneRunningContainer")
    void postgresContainer_givenTwoContextsWithReuseEnabled_sharesOneRunningContainer() {
        TestcontainersConfiguration.getInstance().updateUserConfig(REUSE_PROPERTY, "true");

        container = configuration.postgresContainer(environment);
        var second = configuration.postgresContainer(environment);

        assertThat(second).isSameAs(container);
        assertThat(second.isRunning()).isTrue();
    }
}
