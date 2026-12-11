package be.appify.prefab.apiboundary;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The BOM is how an application keeps every Prefab artifact on one version (decision-020, generated-code support
 * tier), so it has to list every published dependency and nothing that is not one.
 */
class BomTest {
    private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();
    private static final Pattern ARTIFACT_ID = Pattern.compile("<artifactId>(prefab-[a-z-]+)</artifactId>");
    private static final Pattern DEPENDENCY = Pattern.compile(
            "<dependency>\\s*<groupId>([^<]+)</groupId>\\s*<artifactId>[^<]+</artifactId>\\s*"
                    + "<version>([^<]+)</version>\\s*</dependency>");

    /** Published artifacts an application never declares as a dependency. */
    private static final Set<String> NOT_DEPENDENCIES = Set.of("prefab-parent", "prefab-bom", "prefab-maven-plugin", "prefab-rewrite");

    @Test
    void managesEveryPublishedDependencyArtifact() {
        var published = lines(ROOT.resolve("release/central-artifacts.txt")).stream()
                .filter(line -> !line.isBlank() && !line.startsWith("#"))
                .map(line -> line.split("\\s+")[0])
                .filter(artifact -> !NOT_DEPENDENCIES.contains(artifact))
                .collect(Collectors.toCollection(TreeSet::new));

        assertThat(managedArtifacts(ROOT.resolve("bom/pom.xml"))).containsExactlyElementsOf(published);
    }

    @Test
    void managesTheSameArtifactsAsTheParent() {
        var parent = managedArtifacts(ROOT.resolve("pom.xml"));
        parent.removeAll(Set.of("prefab-rewrite"));

        assertThat(managedArtifacts(ROOT.resolve("bom/pom.xml"))).containsExactlyElementsOf(parent);
    }

    @Test
    void usesTheProjectVersionOnlyForPrefabArtifacts() {
        var dependencies = managedDependencies(ROOT.resolve("bom/pom.xml"));

        assertThat(dependencies.stream()
                .filter(dependency -> dependency.groupId().equals("be.appify.prefab"))
                .map(ManagedDependency::version)
                .toList())
                .isNotEmpty()
                .containsOnly("${project.version}");
        assertThat(dependencies.stream()
                .filter(dependency -> !dependency.groupId().equals("be.appify.prefab"))
                .map(ManagedDependency::version)
                .toList())
                .doesNotContain("${project.version}");
    }

    private static TreeSet<String> managedArtifacts(Path pom) {
        return ARTIFACT_ID.matcher(managementSection(pom)).results()
                .map(match -> match.group(1))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static List<ManagedDependency> managedDependencies(Path pom) {
        return DEPENDENCY.matcher(managementSection(pom)).results()
                .map(match -> new ManagedDependency(match.group(1), match.group(2)))
                .toList();
    }

    private static String managementSection(Path pom) {
        var content = read(pom);
        return content.substring(content.indexOf("<dependencyManagement>"), content.indexOf("</dependencyManagement>"));
    }

    private record ManagedDependency(String groupId, String version) {
    }

    private static List<String> lines(Path file) {
        return read(file).lines().toList();
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }
}
