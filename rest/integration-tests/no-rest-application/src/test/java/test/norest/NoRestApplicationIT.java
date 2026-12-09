package test.norest;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class NoRestApplicationIT {
    @Container
    private static final PostgreSQLContainer DATABASE =
            new PostgreSQLContainer("postgres:18.6-alpine");

    @Test
    void packagedApplicationStartsWithoutRestAndPersistsData() throws Exception {
        var executable = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name").toLowerCase().contains("win") ? "java.exe" : "java");
        var jar = Path.of("target", "no-rest-application.jar").toAbsolutePath();
        try (var archive = new JarFile(jar.toFile())) {
            assertThat(archive.getJarEntry("BOOT-INF/classes/schema.sql")).isNull();
            assertThat(archive.getJarEntry("BOOT-INF/classes/db/migration/V1__generated.sql")).isNotNull();
        }
        var outputFile = Files.createTempFile("prefab-no-rest-application-", ".log");
        var application = processBuilder(executable, jar);
        application.environment().put("PREFAB_TEST_DB_URL", DATABASE.getJdbcUrl());
        application.environment().put("PREFAB_TEST_DB_USERNAME", DATABASE.getUsername());
        application.environment().put("PREFAB_TEST_DB_PASSWORD", DATABASE.getPassword());
        application.redirectOutput(outputFile.toFile());
        try {
            var runningApplication = application.start();
            var exited = runningApplication.waitFor(Duration.ofSeconds(90).toMillis(), TimeUnit.MILLISECONDS);
            if (!exited) {
                runningApplication.destroyForcibly();
                runningApplication.waitFor();
            }
            var output = Files.readString(outputFile, StandardCharsets.UTF_8);
            assertThat(exited).withFailMessage("Packaged application did not exit in time:\n%s", output).isTrue();
            assertThat(runningApplication.exitValue()).withFailMessage(output).isZero();
            assertThat(output).contains("NO_REST_APPLICATION_OK");
        } finally {
            Files.deleteIfExists(outputFile);
        }
    }

    private static ProcessBuilder processBuilder(Path executable, Path jar) {
        return new ProcessBuilder(executable.toString(), "-jar", jar.toString()).redirectErrorStream(true);
    }
}
