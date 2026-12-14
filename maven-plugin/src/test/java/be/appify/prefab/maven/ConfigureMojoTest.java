package be.appify.prefab.maven;

import java.nio.file.Path;
import org.apache.maven.model.Build;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigureMojoTest {
    private static final String BUILD_DIRECTORY = Path.of("/work/app/build").toString();
    private static final String TEST_SOURCES = Path.of("/work/app/build/prefab-test-sources").toString();
    private MavenProject project;
    private ConfigureMojo mojo;

    @BeforeEach
    void setUp() {
        project = new MavenProject();
        var build = new Build();
        build.setDirectory(BUILD_DIRECTORY);
        project.getModel().setBuild(build);
        mojo = new ConfigureMojo();
        mojo.project = project;
        mojo.setLog(new SystemStreamLog());
    }

    @Test
    void turnsAnnotationProcessingOn() {
        mojo.execute();

        assertThat(project.getProperties()).containsEntry("maven.compiler.proc", "full");
    }

    @Test
    void keepsAnAnnotationProcessingSettingOfTheProject() {
        project.getProperties().setProperty("maven.compiler.proc", "none");

        mojo.execute();

        assertThat(project.getProperties()).containsEntry("maven.compiler.proc", "none");
    }

    @Test
    void addsTheGeneratedTestSourcesOfTheBuildDirectoryAsTestSourceRoot() {
        mojo.execute();

        assertThat(project.getTestCompileSourceRoots()).containsExactly(TEST_SOURCES);
    }

    @Test
    void addsTheTestSourceRootOnlyOnce() {
        project.addTestCompileSourceRoot(TEST_SOURCES);

        mojo.execute();
        mojo.execute();

        assertThat(project.getTestCompileSourceRoots()).containsExactly(TEST_SOURCES);
    }

    @Test
    void leavesTheMainSourceRootsAlone() {
        mojo.execute();

        assertThat(project.getCompileSourceRoots()).isEmpty();
    }
}
