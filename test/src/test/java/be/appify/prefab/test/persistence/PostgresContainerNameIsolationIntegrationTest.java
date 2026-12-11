package be.appify.prefab.test.persistence;

import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * With Testcontainers reuse enabled, two builds that configure different container names must not end up on the
 * same running container (TASK-356). Reuse matches a container by a hash of its configuration, and the Docker name is
 * not part of that hash, so the name is also set as a label.
 */
class PostgresContainerNameIsolationIntegrationTest {
    private static final String REUSE_PROPERTY = "testcontainers.reuse.enable";
    private static final String NAME_PROPERTY = "prefab.test.postgres.container-name";

    private final PostgresTestAutoConfiguration configuration = new PostgresTestAutoConfiguration();
    private final String suffix = UUID.randomUUID().toString().substring(0, 8);
    private String originalReuse;
    private PostgreSQLContainer first;
    private PostgreSQLContainer second;

    @BeforeEach
    void enableReuse() {
        originalReuse = TestcontainersConfiguration.getInstance().getUserProperty(REUSE_PROPERTY, null);
        TestcontainersConfiguration.getInstance().updateUserConfig(REUSE_PROPERTY, "true");
    }

    @AfterEach
    void restoreReuseAndRemoveContainers() {
        TestcontainersConfiguration.getInstance().updateUserConfig(REUSE_PROPERTY, String.valueOf(originalReuse));
        // A reusable container survives stop(), so it has to be removed explicitly.
        Stream.of(first, second)
                .filter(Objects::nonNull)
                .map(PostgreSQLContainer::getContainerId)
                .forEach(id -> DockerClientFactory.instance().client().removeContainerCmd(id).withForce(true).exec());
    }

    @Test
    @DisplayName("postgresContainer_givenDifferentContainerNamesWithReuseEnabled_startsSeparateContainers")
    void postgresContainer_givenDifferentContainerNamesWithReuseEnabled_startsSeparateContainers() {
        first = configuration.postgresContainer(named("slot_1"));
        second = configuration.postgresContainer(named("slot_2"));

        assertThat(second.getContainerId()).isNotEqualTo(first.getContainerId());
        assertThat(first.isRunning()).isTrue();
        assertThat(second.isRunning()).isTrue();
    }

    private MockEnvironment named(String slot) {
        return new MockEnvironment().withProperty(NAME_PROPERTY, "prefab_postgres_isolation_%s_%s".formatted(slot, suffix));
    }
}
