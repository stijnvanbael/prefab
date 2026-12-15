package be.appify.prefab.benchmark;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class ReferenceAgentTest {
    private static final BenchmarkPaths PATHS = BenchmarkPaths.discover(Path.of("."));

    @TempDir
    Path directory;

    @Test
    void fillsThePlaceholdersOfAReferencePom() throws Exception {
        var task = TaskCatalog.load(PATHS.tasks().resolve("maintenance-eject-code-generation"));
        var workspace = directory.resolve("project");
        new WorkspaceFactory(PATHS, new ProjectVersions("9.9.9", "4.1.2", "21"))
                .create(task, ContextSetup.load(PATHS.contexts(), "none"), workspace, directory.resolve("git.log"));
        assertThat(Files.readString(workspace.resolve("pom.xml"))).contains("prefab-annotation-processor");

        new ReferenceAgent(new ProjectVersions("9.9.9", "4.1.2", "21"))
                .run(new Agent.AgentRun(task, "prompt", workspace, directory, Map.of()));

        assertThat(Files.readString(workspace.resolve("pom.xml")))
                .doesNotContain("@@", "prefab-annotation-processor")
                .contains("<prefab.version>9.9.9</prefab.version>", "<artifactId>prefab-starter-postgres</artifactId>");
        assertThat(workspace.resolve("src/main/java/com/example/catalog/infrastructure/http/BookController.java")).exists();
    }
}
