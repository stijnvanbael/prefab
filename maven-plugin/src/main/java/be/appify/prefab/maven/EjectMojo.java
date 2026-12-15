package be.appify.prefab.maven;

import be.appify.prefab.maven.eject.Change;
import be.appify.prefab.maven.eject.EjectLayout;
import be.appify.prefab.maven.eject.Ejector;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.List;
import org.apache.maven.artifact.DependencyResolutionRequiredException;
import org.apache.maven.model.Dependency;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Execute;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;

/**
 * Ejects a project from Prefab code generation: the generated sources and migrations move into the source tree, the
 * annotations that only the processor reads leave the domain classes, and the annotation processor leaves the
 * {@code pom.xml}. The project then builds and runs without generating anything.
 *
 * <p>This is a one-way operation: from then on the generated code is yours to maintain, and a change to a domain class
 * no longer changes it. It compiles the project first, so what moves is what the current domain model generates. The
 * Prefab runtime libraries stay as dependencies, because the generated code calls them. Use {@code -Dprefab.eject.dryRun}
 * to see what would change.
 */
@Mojo(name = "eject", requiresDependencyResolution = ResolutionScope.COMPILE, threadSafe = true)
@Execute(phase = LifecyclePhase.TEST_COMPILE)
public class EjectMojo extends AbstractMojo {
    private static final String GROUP_ID = "be.appify.prefab";
    private static final String PROCESSOR = "prefab-annotation-processor";

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    MavenProject project;

    /** Reports what would be moved and modified without changing anything. */
    @Parameter(property = "prefab.eject.dryRun", defaultValue = "false")
    boolean dryRun;

    @Override
    public void execute() throws MojoExecutionException {
        if ("pom".equals(project.getPackaging())) {
            getLog().info("Nothing to eject in " + project.getArtifactId() + ": it has pom packaging");
            return;
        }
        warnAboutInheritedProcessor();
        var layout = EjectLayout.of(project);
        List<Change> changes;
        try (var classes = classesOfProject()) {
            changes = new Ejector(layout, classes, dryRun).eject(project.getFile().toPath());
        } catch (IOException | UncheckedIOException e) {
            throw new MojoExecutionException("Cannot eject " + project.getArtifactId() + ": " + e.getMessage(), e);
        }
        report(changes);
    }

    private URLClassLoader classesOfProject() throws MojoExecutionException {
        try {
            var urls = project.getCompileClasspathElements().stream().map(EjectMojo::toUrl).toArray(URL[]::new);
            return new URLClassLoader(urls, ClassLoader.getPlatformClassLoader());
        } catch (DependencyResolutionRequiredException e) {
            throw new MojoExecutionException("Cannot read the compile classpath of " + project.getArtifactId(), e);
        }
    }

    private static URL toUrl(String element) {
        try {
            return Path.of(element).toUri().toURL();
        } catch (MalformedURLException e) {
            throw new UncheckedIOException("Invalid classpath element " + element, e);
        }
    }

    private void warnAboutInheritedProcessor() {
        var declared = project.getOriginalModel().getDependencies().stream().map(Dependency::getArtifactId).toList();
        var inherited = project.getDependencies().stream()
                .filter(dependency -> GROUP_ID.equals(dependency.getGroupId()))
                .map(Dependency::getArtifactId)
                .filter(PROCESSOR::equals)
                .filter(artifact -> !declared.contains(artifact))
                .findFirst();
        inherited.ifPresent(artifact -> getLog().warn(artifact + " is declared in a parent pom, which this goal does not "
                + "edit: remove it there, or the processor keeps generating the classes that were ejected"));
    }

    private void report(List<Change> changes) {
        var prefix = dryRun ? "Would " : "";
        changes.stream().filter(change -> change.kind() == Change.Kind.KEPT).forEach(change -> getLog().warn(
                "Kept " + change.path() + ": it exists with other content, so the generated version was not copied"));
        changes.stream().filter(change -> change.kind() != Change.Kind.KEPT && change.kind() != Change.Kind.UNCHANGED)
                .forEach(change -> getLog().info(prefix + describe(change)));
        var copied = count(changes, Change.Kind.COPIED);
        var stripped = count(changes, Change.Kind.STRIPPED);
        var edited = count(changes, Change.Kind.EDITED);
        var kept = count(changes, Change.Kind.KEPT);
        if (copied + stripped + edited + kept == 0) {
            getLog().info("Nothing to eject: " + project.getArtifactId() + " is already ejected");
            return;
        }
        getLog().info("Eject of " + project.getArtifactId() + ": copied " + copied + ", stripped " + stripped
                + ", pom edited " + edited + ", kept " + kept
                + (dryRun ? ". Dry run, nothing was changed: leave out -Dprefab.eject.dryRun to eject." : "."));
    }

    private static String describe(Change change) {
        return switch (change.kind()) {
            case COPIED -> "copy " + change.path();
            case STRIPPED -> "strip the Prefab annotations from " + change.path();
            case EDITED -> "remove the annotation processor from " + change.path();
            case KEPT, UNCHANGED -> change.path().toString();
        };
    }

    private static long count(List<Change> changes, Change.Kind kind) {
        return changes.stream().filter(change -> change.kind() == kind).count();
    }
}
