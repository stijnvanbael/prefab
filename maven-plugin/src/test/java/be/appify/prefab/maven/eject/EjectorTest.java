package be.appify.prefab.maven.eject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class EjectorTest {
    private static final String POM = """
            <project>
                <dependencies>
                    <dependency>
                        <groupId>be.appify.prefab</groupId>
                        <artifactId>prefab-annotation-processor</artifactId>
                        <scope>provided</scope>
                    </dependency>
                </dependencies>
            </project>
            """;

    @TempDir
    Path project;
    private EjectLayout layout;
    private Path pom;

    @BeforeEach
    void setUp() throws IOException {
        layout = new EjectLayout(project, project.resolve("target"), project.resolve("src/main/java"),
                project.resolve("src/test/java"), project.resolve("src/main/resources"));
        pom = project.resolve("pom.xml");
        Files.writeString(pom, POM);
        write("target/generated-sources/annotations/com/example/NoteService.java", "class NoteService {}");
        write("target/generated-test-sources/test-annotations/com/example/NoteTest.java", "class NoteTest {}");
        write("target/prefab-test-sources/com/example/NoteClient.java", "class NoteClient {}");
        write("target/classes/db/migration/V1__generated.sql", "create table note ();");
        write("target/classes/db/migration/prefab-aggregates.txt", "Note");
        write("target/classes/META-INF/async-api/asyncapi.json", "{}");
        write("target/classes/META-INF/prefab/generated-code.properties", "version=1");
        write("src/main/java/com/example/Note.java", """
                package com.example;

                import be.appify.prefab.maven.eject.fixture.ProcessorOnly;

                @ProcessorOnly
                record Note(String text) {
                }
                """);
    }

    @Test
    void movesTheGeneratedSourcesIntoTheSourceTree() {
        ejector(false).eject(pom);

        assertThat(project.resolve("src/main/java/com/example/NoteService.java")).hasContent("class NoteService {}");
        assertThat(project.resolve("src/test/java/com/example/NoteTest.java")).exists();
        assertThat(project.resolve("src/test/java/com/example/NoteClient.java")).exists();
        assertThat(project.resolve("target/generated-sources/annotations/com/example/NoteService.java")).doesNotExist();
    }

    @Test
    void copiesTheMigrationsAndTheResourcesTheRuntimeReads() {
        ejector(false).eject(pom);

        assertThat(project.resolve("src/main/resources/db/migration/V1__generated.sql")).exists();
        assertThat(project.resolve("src/main/resources/META-INF/async-api/asyncapi.json")).exists();
    }

    @Test
    void leavesWhatOnlyTheProcessorNeedsInTheBuildDirectory() {
        ejector(false).eject(pom);

        assertThat(project.resolve("src/main/resources/db/migration/prefab-aggregates.txt")).doesNotExist();
        assertThat(project.resolve("src/main/resources/META-INF/prefab/generated-code.properties")).doesNotExist();
    }

    @Test
    void removesTheProcessorFromThePomAndTheAnnotationsFromTheDomainClass() throws IOException {
        ejector(false).eject(pom);

        assertThat(Files.readString(pom)).doesNotContain("prefab-annotation-processor");
        assertThat(project.resolve("src/main/java/com/example/Note.java")).hasContent("""
                package com.example;


                record Note(String text) {
                }
                """);
    }

    @Test
    void keepsAManualOverrideOfAGeneratedClass() throws IOException {
        write("src/main/java/com/example/NoteService.java", "class NoteService { /* mine */ }");

        var changes = ejector(false).eject(pom);

        assertThat(project.resolve("src/main/java/com/example/NoteService.java")).hasContent("class NoteService { /* mine */ }");
        assertThat(changes).contains(new Change(Change.Kind.KEPT, Path.of("src/main/java/com/example/NoteService.java")));
    }

    @Test
    void isIdempotent() throws IOException {
        ejector(false).eject(pom);
        var sources = snapshot();

        var second = ejector(false).eject(pom);

        assertThat(second).extracting(Change::kind).containsOnly(Change.Kind.UNCHANGED);
        assertThat(snapshot()).isEqualTo(sources);
    }

    @Test
    void reportsTheSameChangesInADryRunAndChangesNothing() throws IOException {
        var before = snapshot();

        var dryRun = ejector(true).eject(pom);

        assertThat(snapshot()).isEqualTo(before);
        assertThat(dryRun).extracting(Change::kind).contains(Change.Kind.COPIED, Change.Kind.STRIPPED, Change.Kind.EDITED);
        assertThat(ejector(false).eject(pom)).isEqualTo(dryRun);
    }

    private Ejector ejector(boolean dryRun) {
        var stripper = new AnnotationStripper(getClass().getClassLoader(), "be.appify.prefab.maven.eject.fixture.");
        return new Ejector(layout, stripper, dryRun);
    }

    private List<String> snapshot() throws IOException {
        try (var files = Files.walk(project)) {
            return files.filter(Files::isRegularFile).sorted().map(file -> {
                try {
                    return project.relativize(file) + "=" + Files.readString(file);
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
        }
    }

    private void write(String relative, String content) throws IOException {
        var file = project.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }
}
