package be.appify.prefab.maven.eject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class FileEjectorTest {
    @TempDir
    Path project;
    private Path from;
    private Path to;

    @BeforeEach
    void setUp() {
        from = project.resolve("target/generated");
        to = project.resolve("src/main/java");
    }

    @Test
    void copiesAFileIntoTheMatchingPackage() throws IOException {
        write(from.resolve("com/example/Service.java"), "class Service {}");

        var changes = ejector(false).copy(from, to, path -> true, false);

        assertThat(changes).containsExactly(new Change(Change.Kind.COPIED, Path.of("src/main/java/com/example/Service.java")));
        assertThat(to.resolve("com/example/Service.java")).hasContent("class Service {}");
    }

    @Test
    void neverOverwritesAFileWithOtherContent() throws IOException {
        write(from.resolve("Service.java"), "generated");
        write(to.resolve("Service.java"), "manual override");

        var changes = ejector(false).copy(from, to, path -> true, true);

        assertThat(changes).extracting(Change::kind).containsExactly(Change.Kind.KEPT);
        assertThat(to.resolve("Service.java")).hasContent("manual override");
    }

    @Test
    void reportsAFileWithTheSameContentAsUnchanged() throws IOException {
        write(from.resolve("Service.java"), "same");
        write(to.resolve("Service.java"), "same");

        var changes = ejector(false).copy(from, to, path -> true, false);

        assertThat(changes).extracting(Change::kind).containsExactly(Change.Kind.UNCHANGED);
    }

    @Test
    void removesTheOriginalsWhenAsked() throws IOException {
        write(from.resolve("Service.java"), "generated");

        ejector(false).copy(from, to, path -> true, true);

        assertThat(from.resolve("Service.java")).doesNotExist();
    }

    @Test
    void changesNothingInADryRun() throws IOException {
        write(from.resolve("Service.java"), "generated");

        var changes = ejector(true).copy(from, to, path -> true, true);

        assertThat(changes).extracting(Change::kind).containsExactly(Change.Kind.COPIED);
        assertThat(to).doesNotExist();
        assertThat(from.resolve("Service.java")).exists();
    }

    @Test
    void copiesOnlyTheFilesThatMatchTheFilter() throws IOException {
        write(from.resolve("Service.java"), "generated");
        write(from.resolve("notes.txt"), "notes");

        var changes = ejector(false).copy(from, to, path -> path.toString().endsWith(".java"), false);

        assertThat(changes).hasSize(1);
        assertThat(to.resolve("notes.txt")).doesNotExist();
    }

    @Test
    void doesNothingWhenThereIsNothingToCopyFrom() {
        assertThat(ejector(false).copy(from, to, path -> true, true)).isEqualTo(List.of());
    }

    private FileEjector ejector(boolean dryRun) {
        var layout = new EjectLayout(project, project.resolve("target"), to, project.resolve("src/test/java"),
                project.resolve("src/main/resources"));
        return new FileEjector(layout, dryRun);
    }

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }
}
