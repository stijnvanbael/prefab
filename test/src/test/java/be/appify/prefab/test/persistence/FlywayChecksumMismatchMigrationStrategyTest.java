package be.appify.prefab.test.persistence;

import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationInfoService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.env.MockEnvironment;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FlywayChecksumMismatchMigrationStrategyTest {

    private static final String AUTO_CLEAN = "prefab.flyway.auto-clean-on-mismatch";
    private static final String CONTAINER_URL = "jdbc:postgresql://localhost:32768/app";

    static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("prefab container, nothing configured", CONTAINER_URL, null, true, true),
                Arguments.of("prefab container, switched off", CONTAINER_URL, "false", true, false),
                Arguments.of("no container, nothing configured", null, null, false, false),
                Arguments.of("real database, nothing configured",
                        "jdbc:postgresql://db.example.com:5432/app", null, true, false),
                Arguments.of("real database on a container host, other port",
                        "jdbc:postgresql://localhost:5432/app", null, true, false),
                Arguments.of("real database, switched on", "jdbc:postgresql://db.example.com:5432/app", "true",
                        true, true));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("scenarios")
    @DisplayName("autoCleanEnabled")
    void autoCleanEnabled(String scenario, String datasourceUrl, String property, boolean containerStarted,
                          boolean expected) {
        var environment = new MockEnvironment();
        if (datasourceUrl != null) {
            environment.setProperty("spring.datasource.url", datasourceUrl);
        }
        if (property != null) {
            environment.setProperty(AUTO_CLEAN, property);
        }

        var enabled = FlywayChecksumMismatchMigrationStrategy.autoCleanEnabled(
                environment, containerStarted ? container() : null);

        assertThat(enabled).isEqualTo(expected);
    }

    @Test
    @DisplayName("migrate_givenChecksumMismatchOnPrefabContainer_cleansBeforeMigrating")
    void migrate_givenChecksumMismatchOnPrefabContainer_cleansBeforeMigrating() {
        var flyway = flywayWithChecksumMismatch();
        var environment = new MockEnvironment().withProperty("spring.datasource.url", CONTAINER_URL);

        strategy(environment, container()).migrate(flyway);

        var order = org.mockito.Mockito.inOrder(flyway);
        order.verify(flyway).clean();
        order.verify(flyway).migrate();
    }

    @Test
    @DisplayName("migrate_givenChecksumMismatchOnOtherDatabase_migratesWithoutCleaning")
    void migrate_givenChecksumMismatchOnOtherDatabase_migratesWithoutCleaning() {
        var flyway = flywayWithChecksumMismatch();
        var environment = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://db.example.com:5432/app");

        strategy(environment, container()).migrate(flyway);

        verify(flyway, never()).clean();
        verify(flyway).migrate();
    }

    @SuppressWarnings("unchecked")
    private static org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy strategy(
            MockEnvironment environment, PostgreSQLContainer container) {
        ObjectProvider<PostgreSQLContainer> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(container);
        return new FlywayChecksumMismatchMigrationStrategy().flywayMigrationStrategy(environment, provider);
    }

    private static PostgreSQLContainer container() {
        var container = mock(PostgreSQLContainer.class);
        when(container.getHost()).thenReturn("localhost");
        when(container.getFirstMappedPort()).thenReturn(32768);
        return container;
    }

    private static Flyway flywayWithChecksumMismatch() {
        var migration = mock(MigrationInfo.class);
        when(migration.isChecksumMatching()).thenReturn(false);
        var info = mock(MigrationInfoService.class);
        when(info.applied()).thenReturn(new MigrationInfo[]{migration});
        var flyway = mock(Flyway.class);
        when(flyway.info()).thenReturn(info);
        return flyway;
    }
}
