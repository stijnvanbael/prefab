package be.appify.prefab.test;

import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.test.persistence.FlywayChecksumMismatchMigrationStrategy;
import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * Annotation to mark integration tests that require the full application context.
 * <p>
 * This annotation combines {@link SpringBootTest} and {@link AutoConfigureMockMvc}, and activates the "test" profile.
 * Test-specific configurations for PostgreSQL, Kafka, Pub/Sub, SNS/SQS, and MongoDB are auto-discovered via Spring's
 * autoconfiguration mechanism.
 * <p>
 * When Flyway is on the classpath, this annotation also registers a migration strategy that automatically drops the
 * schema and retries if there is a checksum mismatch for the last applied migration.
 * <p>
 * The default backend is in memory. In container mode, Testcontainers for the applicable platforms are
 * automatically provisioned and configured via Spring Boot autoconfiguration.
 */
@Documented
@Target(TYPE)
@Retention(RUNTIME)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(FlywayChecksumMismatchMigrationStrategy.class)
@PrefabApi
public @interface IntegrationTest {

    /**
     * Whether this test class runs against real infrastructure (Testcontainers) instead of the in-memory backend.
     * <p>
     * When {@code true}, {@code prefab.test.containers=true} is applied with the highest precedence, and the test
     * class gets its own cached application context. When {@code false} (the default), the
     * {@code prefab.test.containers} property decides (in memory when absent or false). An explicit
     * {@code @TestPropertySource} setting on a test overrides application configuration, but not
     * {@code @IntegrationTest(containers = true)}.
     *
     * @return {@code true} to force containers for this test class
     */
    boolean containers() default false;
}
