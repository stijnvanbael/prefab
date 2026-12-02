package be.appify.prefab.maven;

import java.io.File;
import java.util.List;
import java.util.Set;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

/**
 * Installs the AI-agent guidance for the Prefab version of this plugin into the project in the current directory.
 *
 * <p>Run it once with the Prefab version the project uses, and again after upgrading Prefab:
 * {@code mvn be.appify.prefab:prefab-maven-plugin:<version>:install-agent-guidance}. No project descriptor is needed.
 */
@Mojo(name = "install-agent-guidance", requiresProject = false, aggregator = true)
public class InstallAgentGuidanceMojo extends AbstractMojo {
    private static final String GROUP_ID = "be.appify.prefab";

    /** The directory to install into. Defaults to the directory Maven was started in. */
    @Parameter(property = "prefab.agent.directory", defaultValue = "${session.executionRootDirectory}")
    File directory;

    /**
     * Comma-separated agents to prepare: {@code claude}, {@code agents}, {@code copilot}, {@code cursor}. The docs in
     * {@code docs/prefab/} are always installed.
     */
    @Parameter(property = "prefab.agent.targets", defaultValue = "claude,agents")
    String targets;

    /**
     * The projects of the build; a single stand-in without dependencies when there is no {@code pom.xml}. The goal is
     * an aggregator so it runs once per build, however many modules the reactor has.
     */
    @Parameter(defaultValue = "${session.projects}", readonly = true)
    List<MavenProject> projects;

    @Override
    public void execute() throws MojoExecutionException {
        Set<GuidanceTarget> requested;
        try {
            requested = GuidanceTarget.parse(targets);
        } catch (IllegalArgumentException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
        var installer = AgentGuidanceInstaller.packaged();
        var report = installer.install(directory.toPath(), requested);
        getLog().info("Prefab agent guidance " + report.version() + ": " + report.written().size() + " written, "
                + report.unchanged().size() + " unchanged, " + report.removed().size() + " removed.");
        report.skipped().forEach(skipped -> getLog().warn("Skipped " + skipped));
        warnAboutVersionMismatch(report.version());
    }

    private void warnAboutVersionMismatch(String guidanceVersion) {
        if (projects == null) {
            return;
        }
        projects.stream()
                .flatMap(project -> project.getDependencies().stream())
                .filter(dependency -> GROUP_ID.equals(dependency.getGroupId()))
                .filter(dependency -> dependency.getVersion() != null
                        && !dependency.getVersion().equals(guidanceVersion))
                .findFirst()
                .ifPresent(dependency -> getLog().warn("This project uses " + dependency.getArtifactId() + " "
                        + dependency.getVersion() + " but the guidance describes Prefab " + guidanceVersion
                        + ". Run the goal with plugin version " + dependency.getVersion() + " to match it."));
    }
}
