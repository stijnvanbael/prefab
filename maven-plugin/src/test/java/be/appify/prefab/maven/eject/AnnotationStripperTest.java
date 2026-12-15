package be.appify.prefab.maven.eject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class AnnotationStripperTest {
    private final AnnotationStripper stripper = new AnnotationStripper(getClass().getClassLoader(),
            "be.appify.prefab.maven.eject.fixture.");

    @Test
    void removesAnAnnotationOnItsOwnLineWithItsImport() {
        var source = """
                package com.example;

                import be.appify.prefab.maven.eject.fixture.ProcessorOnly;

                @ProcessorOnly
                public record Note(String text) {
                }
                """;

        assertThat(stripper.strip(source)).isEqualTo("""
                package com.example;


                public record Note(String text) {
                }
                """);
    }

    @Test
    void removesAnAnnotationWithItsArgumentsAndTheImportsOfTheArguments() {
        var source = """
                package com.example;

                import be.appify.prefab.maven.eject.fixture.ProcessorOnly;
                import be.appify.prefab.maven.eject.fixture.ProcessorOnly.Mode;

                @ProcessorOnly(mode = Mode.SECOND)
                public record Note(String text) {
                }
                """;

        assertThat(stripper.strip(source)).doesNotContain("ProcessorOnly", "Mode");
    }

    @Test
    void removesAnAnnotationInTheMiddleOfALine() {
        var source = """
                import be.appify.prefab.maven.eject.fixture.ProcessorOnly;

                record Note(@ProcessorOnly String text, int number) {
                }
                """;

        assertThat(stripper.strip(source)).contains("record Note(String text, int number) {");
    }

    @Test
    void removesAnAnnotationThatIsWrittenWithItsFullName() {
        var source = """
                @be.appify.prefab.maven.eject.fixture.ProcessorOnly
                record Note(String text) {
                }
                """;

        assertThat(stripper.strip(source)).isEqualTo("record Note(String text) {\n}\n");
    }

    @Test
    void removesAnAnnotationThatAWildcardImportBrings() {
        var source = """
                import be.appify.prefab.maven.eject.fixture.*;

                @ProcessorOnly
                record Note(String text) {
                }
                """;

        assertThat(stripper.strip(source)).doesNotContain("@ProcessorOnly").contains("record Note");
    }

    @Test
    void removesAnAnnotationAsAWholeWithTheAnnotationsInsideIt() {
        var source = """
                import be.appify.prefab.maven.eject.fixture.ProcessorOnly;
                import be.appify.prefab.maven.eject.fixture.Wrapper;

                @Wrapper({@ProcessorOnly, @ProcessorOnly})
                record Note(String text) {
                }
                """;

        assertThat(stripper.strip(source)).isEqualTo("\nrecord Note(String text) {\n}\n");
    }

    @Test
    void keepsAnAnnotationTheRuntimeReads() {
        var source = """
                import be.appify.prefab.maven.eject.fixture.ReadAtRuntime;

                @ReadAtRuntime
                record Note(String text) {
                }
                """;

        assertThat(stripper.strip(source)).isEqualTo(source);
    }

    @Test
    void keepsAnAnnotationOfAnotherLibrary() {
        var source = """
                import jakarta.validation.constraints.NotBlank;

                record Note(@NotBlank String text) {
                }
                """;

        assertThat(stripper.strip(source)).isEqualTo(source);
    }

    @Test
    void keepsAnImportThatTheRestOfTheFileUses() {
        var source = """
                import be.appify.prefab.maven.eject.fixture.ProcessorOnly;
                import be.appify.prefab.maven.eject.fixture.ProcessorOnly.Mode;

                @ProcessorOnly(mode = Mode.FIRST)
                record Note(String text) {
                    static final Mode MODE = Mode.SECOND;
                }
                """;

        assertThat(stripper.strip(source))
                .doesNotContain("import be.appify.prefab.maven.eject.fixture.ProcessorOnly;")
                .contains("import be.appify.prefab.maven.eject.fixture.ProcessorOnly.Mode;");
    }

    @Test
    void keepsWindowsLineEndings() {
        var source = "import be.appify.prefab.maven.eject.fixture.ProcessorOnly;\r\n\r\n@ProcessorOnly\r\nrecord Note() {\r\n}\r\n";

        assertThat(stripper.strip(source)).isEqualTo("\r\nrecord Note() {\r\n}\r\n");
    }

    @Test
    void writesTheStrippedSourceBackToTheFile(@TempDir Path directory) throws IOException {
        var file = directory.resolve("Note.java");
        Files.writeString(file, "@be.appify.prefab.maven.eject.fixture.ProcessorOnly\nrecord Note() {\n}\n");

        assertThat(stripper.strip(file, true)).isTrue();

        assertThat(file).hasContent("record Note() {\n}\n");
        assertThat(stripper.strip(file, true)).isFalse();
    }

    @Test
    void leavesTheFileAloneInADryRun(@TempDir Path directory) throws IOException {
        var file = directory.resolve("Note.java");
        var source = "@be.appify.prefab.maven.eject.fixture.ProcessorOnly\nrecord Note() {\n}\n";
        Files.writeString(file, source);

        assertThat(stripper.strip(file, false)).isTrue();

        assertThat(file).hasContent(source);
    }
}
