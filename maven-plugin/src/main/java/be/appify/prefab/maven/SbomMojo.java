package be.appify.prefab.maven;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Properties;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Plugin;
import org.apache.maven.plugin.BuildPluginManager;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecution;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.descriptor.MojoDescriptor;
import org.apache.maven.plugins.annotations.Component;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.configuration.PlexusConfiguration;
import org.codehaus.plexus.util.xml.Xpp3Dom;

/**
 * Generates the CycloneDX SBOM of an application: the dependencies it ships, as the inventory a vulnerability scanner or
 * a customer's security review reads.
 *
 * <p>It runs the CycloneDX Maven plugin with the settings of Prefab's own release SBOMs, so that a project declares this
 * plugin and nothing else. Test and provided dependencies (the annotation processors) are left out, because they are not
 * part of what runs. The file is written to {@code META-INF/sbom/application.cdx.json} of the classes, where Spring Boot
 * Actuator's {@code sbom} endpoint reads it, so it ends up in the jar; it is also attached to the project with the
 * classifier {@code cyclonedx}. Needs network access, like the CycloneDX plugin it runs.
 */
@Mojo(name = "sbom", defaultPhase = LifecyclePhase.PREPARE_PACKAGE, requiresDependencyResolution = ResolutionScope.RUNTIME,
        threadSafe = true)
public class SbomMojo extends AbstractMojo {
    private static final String CYCLONEDX_GROUP_ID = "org.cyclonedx";
    private static final String CYCLONEDX_ARTIFACT_ID = "cyclonedx-maven-plugin";
    private static final String CYCLONEDX_GOAL = "makeBom";
    private static final String CYCLONEDX_VERSION_FILE = "/sbom/cyclonedx.properties";

    /** Skips the goal, for example in a build that has no network access. */
    @Parameter(property = "prefab.sbom.skip", defaultValue = "false")
    boolean skip;

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    MavenProject project;

    @Parameter(defaultValue = "${session}", readonly = true, required = true)
    MavenSession session;

    @Component
    BuildPluginManager pluginManager;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("Skipping the SBOM (prefab.sbom.skip)");
            return;
        }
        var cyclonedx = cyclonedx();
        try {
            var descriptor = pluginManager.getMojoDescriptor(cyclonedx, CYCLONEDX_GOAL,
                    project.getRemotePluginRepositories(), session.getRepositorySession());
            pluginManager.executeMojo(session, new MojoExecution(descriptor, withDefaults(configuration(), descriptor)));
        } catch (MojoExecutionException | MojoFailureException e) {
            throw e;
        } catch (Exception e) {
            throw new MojoExecutionException("Could not run " + CYCLONEDX_ARTIFACT_ID + " " + cyclonedx.getVersion()
                    + " to generate the SBOM", e);
        }
    }

    Plugin cyclonedx() {
        var plugin = new Plugin();
        plugin.setGroupId(CYCLONEDX_GROUP_ID);
        plugin.setArtifactId(CYCLONEDX_ARTIFACT_ID);
        plugin.setVersion(cyclonedxVersion());
        return plugin;
    }

    Xpp3Dom configuration() {
        var configuration = new Xpp3Dom("configuration");
        setting(configuration, "outputFormat", "json");
        setting(configuration, "schemaVersion", "1.6");
        setting(configuration, "projectType", "application");
        setting(configuration, "includeTestScope", "false");
        setting(configuration, "includeProvidedScope", "false");
        // An application is usually never deployed, which the CycloneDX plugin would take as a reason to skip it.
        setting(configuration, "skipNotDeployed", "false");
        setting(configuration, "outputDirectory", project.getBuild().getOutputDirectory() + "/META-INF/sbom");
        setting(configuration, "outputName", "application.cdx");
        return configuration;
    }

    /**
     * The settings of the goal complete with the expressions of its other parameters ({@code ${project}},
     * {@code ${session}}, ...). Maven fills those in when it runs a goal from the lifecycle, but not when a goal runs
     * another one, so without them the CycloneDX plugin finds no project.
     */
    private static Xpp3Dom withDefaults(Xpp3Dom configuration, MojoDescriptor descriptor) {
        return Xpp3Dom.mergeXpp3Dom(configuration, toXpp3Dom(descriptor.getMojoConfiguration()));
    }

    private static Xpp3Dom toXpp3Dom(PlexusConfiguration source) {
        var dom = new Xpp3Dom(source.getName());
        dom.setValue(source.getValue(null));
        for (var attribute : source.getAttributeNames()) {
            dom.setAttribute(attribute, source.getAttribute(attribute));
        }
        for (var child : source.getChildren()) {
            dom.addChild(toXpp3Dom(child));
        }
        return dom;
    }

    private static void setting(Xpp3Dom configuration, String name, String value) {
        var child = new Xpp3Dom(name);
        child.setValue(value);
        configuration.addChild(child);
    }

    /** The version of the CycloneDX plugin that Prefab builds and tests its own SBOMs with. */
    private static String cyclonedxVersion() {
        var properties = new Properties();
        try (var stream = SbomMojo.class.getResourceAsStream(CYCLONEDX_VERSION_FILE)) {
            if (stream == null) {
                throw new IllegalStateException("The plugin does not contain " + CYCLONEDX_VERSION_FILE);
            }
            properties.load(stream);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + CYCLONEDX_VERSION_FILE, e);
        }
        return properties.getProperty("version");
    }
}
