package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MigrateBinaryContentTest implements RewriteTest {
    /** The type of the previous release; it is on the classpath when the recipe runs. */
    private static final String PREVIOUS_BINARY = """
            package be.appify.prefab.core.domain;
            public record Binary(String name, String contentType, java.io.File data) {}
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new MigrateBinaryContent())
                .parser(JavaParser.fromJavaVersion().dependsOn(PREVIOUS_BINARY));
    }

    @Test
    void createsABinaryFromThePathOfTheFile() {
        rewriteRun(java("""
                import be.appify.prefab.core.domain.Binary;
                import java.io.File;

                class Images {
                    Binary image(File file) {
                        return new Binary("anvil.png", "image/png", file);
                    }
                }
                """, """
                import be.appify.prefab.core.domain.Binary;
                import java.io.File;

                class Images {
                    Binary image(File file) {
                        return Binary.of("anvil.png", "image/png", file.toPath());
                    }
                }
                """));
    }

    @Test
    void readsTheSizeFromTheBinary() {
        rewriteRun(java("""
                import be.appify.prefab.core.domain.Binary;

                class Images {
                    boolean isLarge(Binary image) {
                        return image.data().length() > 1024;
                    }
                }
                """, """
                import be.appify.prefab.core.domain.Binary;

                class Images {
                    boolean isLarge(Binary image) {
                        return image.size() > 1024;
                    }
                }
                """));
    }

    @Test
    void opensTheContentThroughTheBinary() {
        rewriteRun(java("""
                import be.appify.prefab.core.domain.Binary;
                import java.io.FileInputStream;
                import java.io.IOException;

                class Images {
                    byte[] read(Binary image) throws IOException {
                        try (var stream = new FileInputStream(image.data())) {
                            return stream.readAllBytes();
                        }
                    }
                }
                """, """
                import be.appify.prefab.core.domain.Binary;
                import java.io.IOException;

                class Images {
                    byte[] read(Binary image) throws IOException {
                        try (var stream = image.openStream()) {
                            return stream.readAllBytes();
                        }
                    }
                }
                """));
    }

    @Test
    void keepsTheFileInputStreamImportWhileOtherCodeUsesIt() {
        rewriteRun(java("""
                import be.appify.prefab.core.domain.Binary;
                import java.io.File;
                import java.io.FileInputStream;
                import java.io.IOException;
                import java.io.InputStream;

                class Images {
                    InputStream open(Binary image) throws IOException {
                        return new FileInputStream(image.data());
                    }

                    InputStream open(File file) throws IOException {
                        return new FileInputStream(file);
                    }
                }
                """, """
                import be.appify.prefab.core.domain.Binary;
                import java.io.File;
                import java.io.FileInputStream;
                import java.io.IOException;
                import java.io.InputStream;

                class Images {
                    InputStream open(Binary image) throws IOException {
                        return image.openStream();
                    }

                    InputStream open(File file) throws IOException {
                        return new FileInputStream(file);
                    }
                }
                """));
    }

    @Test
    void leavesOtherUsesOfTheFileAlone() {
        rewriteRun(java("""
                import be.appify.prefab.core.domain.Binary;

                class Images {
                    String path(Binary image) {
                        return image.data().getAbsolutePath();
                    }
                }
                """));
    }
}
