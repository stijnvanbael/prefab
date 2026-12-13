package be.appify.prefab.maven;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Build;
import org.apache.maven.model.Plugin;
import org.apache.maven.plugin.BuildPluginManager;
import org.apache.maven.plugin.MojoExecution;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.PluginResolutionException;
import org.apache.maven.plugin.descriptor.MojoDescriptor;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.configuration.xml.XmlPlexusConfiguration;
import org.codehaus.plexus.util.xml.Xpp3Dom;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.repository.RemoteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SbomMojoTest {
    private final BuildPluginManager pluginManager = mock(BuildPluginManager.class);
    private final MavenSession session = mock(MavenSession.class);
    private final RepositorySystemSession repositorySession = mock(RepositorySystemSession.class);
    private final MojoDescriptor descriptor = new MojoDescriptor();
    private final List<RemoteRepository> repositories = List.of();
    private SbomMojo mojo;

    @BeforeEach
    void setUp() {
        var project = mock(MavenProject.class);
        var build = new Build();
        build.setOutputDirectory("/work/app/target/classes");
        when(project.getBuild()).thenReturn(build);
        when(project.getRemotePluginRepositories()).thenReturn(repositories);
        when(session.getRepositorySession()).thenReturn(repositorySession);
        mojo = new SbomMojo();
        mojo.project = project;
        mojo.session = session;
        mojo.pluginManager = pluginManager;
        mojo.setLog(new SystemStreamLog());
    }

    @Test
    void runsTheCycloneDxPluginOfTheVersionPrefabBuildsItsOwnSbomsWith() throws Exception {
        when(pluginManager.getMojoDescriptor(any(), eq("makeBom"), eq(repositories), eq(repositorySession)))
                .thenReturn(descriptor);

        mojo.execute();

        var plugin = ArgumentCaptor.forClass(Plugin.class);
        verify(pluginManager).getMojoDescriptor(plugin.capture(), eq("makeBom"), eq(repositories), eq(repositorySession));
        assertThat(plugin.getValue().getGroupId()).isEqualTo("org.cyclonedx");
        assertThat(plugin.getValue().getArtifactId()).isEqualTo("cyclonedx-maven-plugin");
        assertThat(plugin.getValue().getVersion()).matches("\\d+\\.\\d+\\.\\d+");
        var execution = ArgumentCaptor.forClass(MojoExecution.class);
        verify(pluginManager).executeMojo(eq(session), execution.capture());
        assertThat(execution.getValue().getMojoDescriptor()).isSameAs(descriptor);
    }

    @Test
    void generatesAJsonSbomOfWhatTheApplicationShipsWhereActuatorReadsIt() {
        assertThat(settings()).containsEntry("outputFormat", "json")
                .containsEntry("projectType", "application")
                .containsEntry("includeTestScope", "false")
                .containsEntry("includeProvidedScope", "false")
                .containsEntry("skipNotDeployed", "false")
                .containsEntry("outputDirectory", "/work/app/target/classes/META-INF/sbom")
                .containsEntry("outputName", "application.cdx");
    }

    @Test
    void completesTheSettingsWithTheExpressionsOfTheOtherParametersOfTheGoal() throws Exception {
        var defaults = new XmlPlexusConfiguration("configuration");
        defaults.addChild("project", "${project}");
        descriptor.setMojoConfiguration(defaults);
        when(pluginManager.getMojoDescriptor(any(), any(), any(), any())).thenReturn(descriptor);

        mojo.execute();

        var execution = ArgumentCaptor.forClass(MojoExecution.class);
        verify(pluginManager).executeMojo(eq(session), execution.capture());
        var configuration = execution.getValue().getConfiguration();
        assertThat(configuration.getChild("outputFormat").getValue()).isEqualTo("json");
        assertThat(configuration.getChild("project").getValue()).isEqualTo("${project}");
    }

    @Test
    void doesNothingWhenSkipped() throws Exception {
        mojo.skip = true;

        mojo.execute();

        verifyNoInteractions(pluginManager);
    }

    @Test
    void failsWithTheCycloneDxVersionWhenThePluginCannotBeResolved() throws Exception {
        when(pluginManager.getMojoDescriptor(any(), any(), any(), any()))
                .thenThrow(new PluginResolutionException(new Plugin(),
                        List.of(), new RuntimeException("offline")));

        assertThatThrownBy(mojo::execute)
                .isInstanceOf(MojoExecutionException.class)
                .hasMessageContaining("cyclonedx-maven-plugin " + mojo.cyclonedx().getVersion());
    }

    @Test
    void passesOnTheFailureOfTheCycloneDxPlugin() throws Exception {
        when(pluginManager.getMojoDescriptor(any(), any(), any(), any())).thenReturn(descriptor);
        var failure = new MojoExecutionException("BOM is invalid");
        doThrow(failure).when(pluginManager).executeMojo(any(), any());

        assertThatThrownBy(mojo::execute).isSameAs(failure);
    }

    private Map<String, String> settings() {
        return Stream.of(mojo.configuration().getChildren())
                .collect(Collectors.toMap(Xpp3Dom::getName, Xpp3Dom::getValue));
    }
}
