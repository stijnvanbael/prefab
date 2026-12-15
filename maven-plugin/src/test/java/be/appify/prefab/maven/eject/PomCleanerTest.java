package be.appify.prefab.maven.eject;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PomCleanerTest {
    private static final String PROCESSOR = """
                <dependency>
                    <groupId>be.appify.prefab</groupId>
                    <artifactId>prefab-annotation-processor</artifactId>
                    <scope>provided</scope>
                </dependency>
            """;

    @Test
    void removesTheProcessorDependencyAndKeepsTheRest() {
        var pom = """
                <project>
                    <dependencies>
                        <dependency>
                            <groupId>be.appify.prefab</groupId>
                            <artifactId>prefab-core</artifactId>
                        </dependency>
                %s    </dependencies>
                </project>
                """.formatted(PROCESSOR);

        assertThat(PomCleaner.withoutProcessors(pom)).isEqualTo("""
                <project>
                    <dependencies>
                        <dependency>
                            <groupId>be.appify.prefab</groupId>
                            <artifactId>prefab-core</artifactId>
                        </dependency>
                    </dependencies>
                </project>
                """);
    }

    @Test
    void removesTheAvroProcessorToo() {
        var pom = PROCESSOR.replace("prefab-annotation-processor", "prefab-avro-processor");

        assertThat(PomCleaner.withoutProcessors(pom)).isEmpty();
    }

    @Test
    void removesTheProcessorFromTheAnnotationProcessorPaths() {
        var pom = """
                <annotationProcessorPaths>
                    <path>
                        <groupId>be.appify.prefab</groupId>
                        <artifactId>prefab-annotation-processor</artifactId>
                        <version>1.0.0</version>
                    </path>
                    <path>
                        <groupId>org.projectlombok</groupId>
                        <artifactId>lombok</artifactId>
                    </path>
                </annotationProcessorPaths>
                """;

        assertThat(PomCleaner.withoutProcessors(pom)).isEqualTo("""
                <annotationProcessorPaths>
                    <path>
                        <groupId>org.projectlombok</groupId>
                        <artifactId>lombok</artifactId>
                    </path>
                </annotationProcessorPaths>
                """);
    }

    @Test
    void leavesTheVersionManagementAlone() {
        var pom = "<dependencyManagement>\n<dependencies>\n" + PROCESSOR + "</dependencies>\n</dependencyManagement>\n";

        assertThat(PomCleaner.withoutProcessors(pom)).isEqualTo(pom);
        assertThat(PomCleaner.declaresProcessor(pom)).isFalse();
    }

    @Test
    void leavesAnArtifactOfAnotherGroupAlone() {
        var pom = PROCESSOR.replace("be.appify.prefab", "com.example");

        assertThat(PomCleaner.withoutProcessors(pom)).isEqualTo(pom);
    }

    @Test
    void doesNotChangeAPomThatHasNoProcessor() {
        var pom = "<project>\n    <dependencies>\n    </dependencies>\n</project>\n";

        assertThat(PomCleaner.declaresProcessor(pom)).isFalse();
    }
}
