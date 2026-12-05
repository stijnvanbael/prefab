package be.appify.prefab.processor.dbmigration;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.tools.JavaFileObject;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.processor.test.ProcessorTestUtil.classpathOptionsWith;
import static be.appify.prefab.processor.test.ProcessorTestUtil.contentsOf;
import static be.appify.prefab.processor.test.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks the compatibility promise that an unchanged model generates no new migration after a minor upgrade
 * (TASK-469, <a href="../../../../../../../../../backlog/docs/compatibility.md">compatibility policy</a>).
 *
 * <p>{@code compatibility/migration/frozen/V1__generated.sql} is the migration that a released Prefab generated for
 * {@code Catalog}. The generation rules (table, column, index and constraint names and types) must not change in a
 * minor release, so today's processor must still generate exactly that file for the model, and must find nothing to
 * add when that file is already on the classpath. A change that makes this test fail changes the generated schema: it
 * is a breaking change, so it needs a changelog entry under <strong>Breaking Changes</strong> that says the next
 * compilation generates a migration, and only then the frozen file is updated.</p>
 */
class FrozenMigrationTest {
    private static final String MODEL = "compatibility/migration/source/Catalog.java";
    private static final String FROZEN = "compatibility/migration/frozen/V1__generated.sql";

    @Test
    void generatesTheMigrationOfThePreviousRelease() throws IOException {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(sourceOf(MODEL));

        assertThat(compilation.status()).isEqualTo(Compilation.Status.SUCCESS);
        assertThat(generated(compilation, "db/migration/V1__generated.sql"))
                .as("the migration generated for the unchanged model; see the class comment before updating %s", FROZEN)
                .isEqualTo(contentsOf(FROZEN));
    }

    @Test
    void generatesNoNewMigrationForAnUnchangedModel() throws IOException {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .withOptions(classpathOptionsWith(classpathWithFrozenMigration()))
                .compile(sourceOf(MODEL));

        assertThat(compilation.status()).isEqualTo(Compilation.Status.SUCCESS);
        assertThat(compilation.generatedFiles().stream()
                .map(JavaFileObject::getName)
                .filter(name -> name.contains("db/migration/")))
                .as("migrations generated next to the frozen one")
                .isEmpty();
    }

    private static String generated(Compilation compilation, String path) throws IOException {
        var file = compilation.generatedFiles().stream()
                .filter(candidate -> candidate.getName().endsWith(path))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Missing generated migration: " + path));
        return file.getCharContent(false).toString();
    }

    private static Path classpathWithFrozenMigration() throws IOException {
        var classpath = Files.createTempDirectory("prefab-frozen-migration");
        var migrations = Files.createDirectories(classpath.resolve(Path.of("db", "migration")));
        Files.writeString(migrations.resolve("V1__generated.sql"), contentsOf(FROZEN));
        return classpath;
    }
}
