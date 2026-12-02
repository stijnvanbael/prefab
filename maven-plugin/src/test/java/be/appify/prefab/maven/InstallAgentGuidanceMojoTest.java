package be.appify.prefab.maven;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.maven.model.Dependency;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InstallAgentGuidanceMojoTest {
    @TempDir
    Path directory;

    @Test
    void installsThePackagedGuidanceIntoTheDirectory() throws Exception {
        var mojo = mojo("claude,agents");

        mojo.execute();

        assertThat(directory.resolve("docs/prefab/agent-cheat-sheet.md")).exists();
        assertThat(directory.resolve(".claude/rules/prefab.md")).exists();
        assertThat(Files.readString(directory.resolve("AGENTS.md"))).contains("docs/prefab/agent-cheat-sheet.md");
    }

    @Test
    void rejectsUnknownTargetsWithoutWritingAnything() throws IOException {
        var mojo = mojo("emacs");

        assertThatThrownBy(mojo::execute)
                .isInstanceOf(MojoExecutionException.class)
                .hasMessageContaining("emacs");
        try (var files = Files.list(directory)) {
            assertThat(files).isEmpty();
        }
    }

    @Test
    void warnsWhenTheProjectUsesAnotherPrefabVersionThanTheGuidance() throws Exception {
        var warnings = new ArrayList<String>();
        var mojo = mojo("claude");
        mojo.setLog(new CapturingLog(warnings));
        mojo.projects = List.of(projectWith("be.appify.prefab", "prefab-core", "0.0.1-other"));

        mojo.execute();

        assertThat(warnings).anyMatch(message -> message.contains("prefab-core 0.0.1-other")
                && message.contains("guidance describes Prefab"));
    }

    @Test
    void staysQuietWhenTheVersionsMatch() throws Exception {
        var warnings = new ArrayList<String>();
        var mojo = mojo("claude");
        mojo.setLog(new CapturingLog(warnings));
        mojo.projects = List.of(projectWith("be.appify.prefab", "prefab-core", GuidanceBundle.fromClasspath().version()));

        mojo.execute();

        assertThat(warnings).isEmpty();
    }

    private InstallAgentGuidanceMojo mojo(String targets) {
        var mojo = new InstallAgentGuidanceMojo();
        mojo.directory = directory.toFile();
        mojo.targets = targets;
        mojo.projects = List.of(new MavenProject());
        return mojo;
    }

    private static MavenProject projectWith(String group, String artifact, String version) {
        var project = new MavenProject();
        var dependency = new Dependency();
        dependency.setGroupId(group);
        dependency.setArtifactId(artifact);
        dependency.setVersion(version);
        project.getModel().setDependencies(List.of(dependency));
        return project;
    }

    private static final class CapturingLog extends SystemStreamLog {
        private final List<String> warnings;

        CapturingLog(List<String> warnings) {
            this.warnings = warnings;
        }

        @Override
        public void warn(CharSequence content) {
            warnings.add(content.toString());
        }
    }
}
