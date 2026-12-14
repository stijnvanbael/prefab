package be.appify.prefab.maven;

import java.nio.file.Path;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

/**
 * Configures the build of a Prefab application, so that a project declares this plugin and nothing else for it: no
 * {@code annotationProcessors} in the compiler plugin and no build-helper plugin.
 *
 * <p>It does two things before anything is compiled:
 * <ul>
 *   <li>Turns annotation processing on ({@code maven.compiler.proc=full}, which the compiler plugin reads when it
 *   compiles), because recent JDKs no longer run the processors found on the class path by themselves. The
 *   {@code prefab-annotation-processor} dependency, with scope {@code provided}, then runs. A value that the project or
 *   the command line sets for the property is kept, and so is a {@code proc} configured on the compiler plugin.</li>
 *   <li>Adds {@code prefab-test-sources} in {@code project.build.directory} as a test source root, where the processor
 *   writes the generated test clients, assertions and conformance tests.</li>
 * </ul>
 */
@Mojo(name = "configure", defaultPhase = LifecyclePhase.INITIALIZE, threadSafe = true)
public class ConfigureMojo extends AbstractMojo {
    static final String PROC_PROPERTY = "maven.compiler.proc";
    static final String TEST_SOURCES_DIRECTORY = "prefab-test-sources";

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    MavenProject project;

    @Override
    public void execute() {
        enableAnnotationProcessing();
        addTestSourceRoot();
    }

    private void enableAnnotationProcessing() {
        if (project.getProperties().getProperty(PROC_PROPERTY) == null) {
            project.getProperties().setProperty(PROC_PROPERTY, "full");
            getLog().debug("Enabled annotation processing: " + PROC_PROPERTY + "=full");
        }
    }

    private void addTestSourceRoot() {
        var root = Path.of(project.getBuild().getDirectory()).resolve(TEST_SOURCES_DIRECTORY).toString();
        if (!project.getTestCompileSourceRoots().contains(root)) {
            project.addTestCompileSourceRoot(root);
            getLog().debug("Added test source root " + root);
        }
    }
}
