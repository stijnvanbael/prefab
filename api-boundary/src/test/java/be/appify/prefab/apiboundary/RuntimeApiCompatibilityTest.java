package be.appify.prefab.apiboundary;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Keeps the binary compatibility check of the runtime artifacts (TASK-456) in line with their tiers: every artifact
 * with API types compares exactly its API tier with the previous release, using the {@code japicmp-maven-plugin}
 * filter in its own {@code pom.xml}.
 */
class RuntimeApiCompatibilityTest {
    private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();
    private static final Path PARENT = ROOT.resolve("pom.xml");

    @Test
    void comparesEveryArtifactThatHasApiTypes() {
        var withApiTypes = RuntimeArtifacts.ARTIFACTS.stream()
                .filter(artifact -> RuntimeArtifacts.classesOf(artifact).stream()
                        .filter(RuntimeArtifacts::isPublicType)
                        .anyMatch(type -> Tiers.of(type) == Tier.API))
                .toList();

        assertThat(comparedArtifacts())
                .as("runtime artifacts that declare japicmp-maven-plugin; an artifact without API types must not, "
                        + "because a filter without includes compares every type")
                .containsExactlyElementsOf(withApiTypes);
    }

    @Test
    void parentLeavesTheFilterToTheModules() {
        var managed = CompatibilityFilter.managed(PARENT);

        assertThat(managed.includes()).as("includes in the parent's japicmp plugin management").isEmpty();
        assertThat(managed.excludes()).as("excludes in the parent's japicmp plugin management").isEmpty();
        assertThat(managed.includeExclusively())
                .as("a package include names one package, as a package marker does not cover subpackages")
                .isTrue();
    }

    @ParameterizedTest
    @MethodSource("comparedArtifacts")
    void filtersByNameOnly(String artifact) {
        assertThat(filterOf(artifact).annotationFilters())
                .as("annotation filters in %s/pom.xml: japicmp applies a package-info marker to all subpackages and "
                        + "lets an exclude win over a type marker; list API packages and types by name", artifact)
                .isEmpty();
    }

    @ParameterizedTest
    @MethodSource("comparedArtifacts")
    void comparesOnlyApiTypes(String artifact) {
        assertThat(CompatibilityRules.comparedNonApiTypes(RuntimeArtifacts.classesOf(artifact), filterOf(artifact)))
                .as("types that %s/pom.xml compares although they are not API; <exclude> them", artifact)
                .isEmpty();
    }

    @ParameterizedTest
    @MethodSource("comparedArtifacts")
    void comparesEveryApiType(String artifact) {
        assertThat(CompatibilityRules.uncomparedApiTypes(RuntimeArtifacts.classesOf(artifact), filterOf(artifact)))
                .as("API types that %s/pom.xml does not compare; <include> the package of a @PrefabApi package "
                        + "marker, or the type of a @PrefabApi type marker", artifact)
                .isEmpty();
    }

    @ParameterizedTest
    @MethodSource("comparedArtifacts")
    void doesNotCompareInternalMembers(String artifact) {
        assertThat(CompatibilityRules.comparedInternalMembers(RuntimeArtifacts.classesOf(artifact), filterOf(artifact)))
                .as("members marked @PrefabInternal that %s/pom.xml compares; <exclude> them as Type#member(...)",
                        artifact)
                .isEmpty();
    }

    static List<String> comparedArtifacts() {
        return RuntimeArtifacts.ARTIFACTS.stream()
                .filter(artifact -> CompatibilityFilter.ofModule(pom(artifact), PARENT).isPresent())
                .toList();
    }

    private static CompatibilityFilter filterOf(String artifact) {
        return CompatibilityFilter.ofModule(pom(artifact), PARENT).orElseThrow();
    }

    private static Path pom(String artifact) {
        return ROOT.resolve(artifact).resolve("pom.xml");
    }
}
