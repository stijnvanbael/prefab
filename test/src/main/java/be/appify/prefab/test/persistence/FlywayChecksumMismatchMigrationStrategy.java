package be.appify.prefab.test.persistence;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Flyway migration strategy that, during tests, automatically drops the schema and retries if there is a checksum
 * mismatch for the last applied migration.
 * <p>
 * This supports the common development scenario where a developer modifies the last migration script and then runs
 * tests. Without this strategy, the test run would fail with a checksum mismatch error.
 * <p>
 * The reset is on for a database that Prefab started as a test container, and off for any other database.
 * {@code prefab.flyway.auto-clean-on-mismatch} overrides both.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(Flyway.class)
public class FlywayChecksumMismatchMigrationStrategy {

    static final String AUTO_CLEAN_PROPERTY = "prefab.flyway.auto-clean-on-mismatch";
    private static final String DATASOURCE_URL_PROPERTY = "spring.datasource.url";

    /** Constructs a new FlywayChecksumMismatchMigrationStrategy. */
    public FlywayChecksumMismatchMigrationStrategy() {
    }

    /**
     * Returns a {@link FlywayMigrationStrategy} that drops the schema and retries if there is a checksum mismatch for
     * the last applied migration, when the reset is on for this datasource.
     *
     * @param environment the environment that may set {@code prefab.flyway.auto-clean-on-mismatch}
     * @param postgresContainer the PostgreSQL container that Prefab started, if any
     * @return the migration strategy
     */
    @Bean
    @ConditionalOnMissingBean(FlywayMigrationStrategy.class)
    public FlywayMigrationStrategy flywayMigrationStrategy(
            Environment environment,
            ObjectProvider<PostgreSQLContainer> postgresContainer
    ) {
        return new ChecksumMismatchMigrationStrategy(autoCleanEnabled(environment, postgresContainer.getIfAvailable()));
    }

    static boolean autoCleanEnabled(Environment environment, PostgreSQLContainer postgresContainer) {
        var explicit = environment.getProperty(AUTO_CLEAN_PROPERTY, Boolean.class);
        return explicit != null ? explicit : isStartedByPrefab(environment, postgresContainer);
    }

    private static boolean isStartedByPrefab(Environment environment, PostgreSQLContainer postgresContainer) {
        var url = environment.getProperty(DATASOURCE_URL_PROPERTY);
        return postgresContainer != null
                && url != null
                && url.startsWith("jdbc:postgresql://%s:%d/".formatted(
                postgresContainer.getHost(), postgresContainer.getFirstMappedPort()));
    }

    private static class ChecksumMismatchMigrationStrategy implements FlywayMigrationStrategy {
        private static final Logger log = LoggerFactory.getLogger(ChecksumMismatchMigrationStrategy.class);

        private final boolean autoClean;

        ChecksumMismatchMigrationStrategy(boolean autoClean) {
            this.autoClean = autoClean;
        }

        @Override
        public void migrate(Flyway flyway) {
            if (autoClean && hasChecksumMismatchForLastMigration(flyway)) {
                log.warn("Checksum mismatch detected for last Flyway migration. Dropping schema and retrying...");
                flyway.clean();
            }
            flyway.migrate();
        }

        private boolean hasChecksumMismatchForLastMigration(Flyway flyway) {
            MigrationInfo[] applied = flyway.info().applied();
            if (applied.length == 0) {
                return false;
            }
            MigrationInfo lastApplied = applied[applied.length - 1];
            return !lastApplied.isChecksumMatching();
        }
    }
}
