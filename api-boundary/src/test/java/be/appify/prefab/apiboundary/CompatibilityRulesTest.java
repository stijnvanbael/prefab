package be.appify.prefab.apiboundary;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/** Proves that the compatibility rules can fail, using the boundary fixtures and filters that miss them on purpose. */
class CompatibilityRulesTest {
    private static final String FIXTURE = "be.appify.prefab.apiboundary.fixture";
    private static JavaClasses fixtures;

    @BeforeAll
    static void importFixtures() {
        fixtures = new ClassFileImporter().importPackages(FIXTURE);
    }

    @Test
    void comparedNonApiTypes_givenApiPackageWithTypeMarkedOtherwise_reportsThoseTypes() {
        var filter = filter(List.of(FIXTURE), List.of(), true);

        assertThat(CompatibilityRules.comparedNonApiTypes(fixtures, filter)).containsExactly(
                FIXTURE + ".InternalHelper (INTERNAL)",
                FIXTURE + ".SupportHelper (GENERATED_CODE_SUPPORT)");
    }

    @Test
    void comparedNonApiTypes_givenPackageIncludeThatCoversSubpackages_reportsTheirTypes() {
        var filter = filter(List.of(FIXTURE), List.of(FIXTURE + ".InternalHelper", FIXTURE + ".SupportHelper"), false);

        assertThat(CompatibilityRules.comparedNonApiTypes(fixtures, filter))
                .contains(FIXTURE + ".untiered.Untiered (INTERNAL)");
    }

    @Test
    void comparedNonApiTypes_givenNonApiTypesExcluded_reportsNothing() {
        var filter = filter(List.of(FIXTURE), List.of(FIXTURE + ".InternalHelper", FIXTURE + ".SupportHelper"), true);

        assertThat(CompatibilityRules.comparedNonApiTypes(fixtures, filter)).isEmpty();
    }

    @Test
    void uncomparedApiTypes_givenOnlyOneApiTypeIncluded_reportsTheOthers() {
        var filter = filter(List.of(FIXTURE + ".CleanApi"), List.of(), true);

        assertThat(CompatibilityRules.uncomparedApiTypes(fixtures, filter))
                .contains(FIXTURE + ".LeakyApi", FIXTURE + ".GenericLeak")
                .doesNotContain(FIXTURE + ".CleanApi");
    }

    @Test
    void uncomparedApiTypes_givenTypeExcludedByName_treatsItAsAcknowledgedBreak() {
        var filter = filter(List.of(FIXTURE), List.of(FIXTURE + ".LeakyApi"), true);

        assertThat(CompatibilityRules.uncomparedApiTypes(fixtures, filter)).doesNotContain(FIXTURE + ".LeakyApi");
    }

    @Test
    void comparedInternalMembers_givenInternalMemberOfComparedType_reportsIt() {
        var filter = filter(List.of(FIXTURE + ".CleanApi"), List.of(), true);

        assertThat(CompatibilityRules.comparedInternalMembers(fixtures, filter))
                .containsExactly(FIXTURE + ".CleanApi.helperForPrefabModules()");
    }

    @Test
    void comparedInternalMembers_givenMemberExcluded_reportsNothing() {
        var filter = filter(List.of(FIXTURE + ".CleanApi"), List.of(FIXTURE + ".CleanApi#helperForPrefabModules()"), true);

        assertThat(CompatibilityRules.comparedInternalMembers(fixtures, filter)).isEmpty();
    }

    @Test
    void annotationFilters_givenMarkerFilters_reportsThem() {
        var filter = filter(List.of("@be.appify.prefab.core.api.PrefabApi"),
                List.of("@be.appify.prefab.core.api.PrefabInternal", FIXTURE + ".InternalHelper"), true);

        assertThat(filter.annotationFilters()).containsExactly(
                "@be.appify.prefab.core.api.PrefabApi", "@be.appify.prefab.core.api.PrefabInternal");
    }

    @Test
    void ofModule_givenModuleThatRunsTheCheck_readsItsFilterAndTheParentDefaults(@TempDir Path directory)
            throws IOException {
        var parent = write(directory.resolve("pom.xml"), """
                <project xmlns="http://maven.apache.org/POM/4.0.0"><build><pluginManagement><plugins><plugin>
                    <artifactId>japicmp-maven-plugin</artifactId>
                    <configuration><parameter><includeExclusively>true</includeExclusively></parameter></configuration>
                </plugin></plugins></pluginManagement></build></project>
                """);
        var module = write(directory.resolve("module.xml"), """
                <project xmlns="http://maven.apache.org/POM/4.0.0"><build><plugins><plugin>
                    <artifactId>japicmp-maven-plugin</artifactId>
                    <configuration><parameter>
                        <includes><include>a.api</include><!-- a comment --><include>a.Type</include></includes>
                        <excludes><exclude>a.api.Hidden</exclude></excludes>
                    </parameter></configuration>
                </plugin></plugins></build></project>
                """);

        assertThat(CompatibilityFilter.ofModule(module, parent))
                .contains(new CompatibilityFilter(List.of("a.api", "a.Type"), List.of("a.api.Hidden"), true));
    }

    @Test
    void ofModule_givenModuleWithoutTheCheck_returnsNothing(@TempDir Path directory) throws IOException {
        var parent = write(directory.resolve("pom.xml"), "<project><build/></project>");
        var module = write(directory.resolve("module.xml"), "<project><build><plugins/></build></project>");

        assertThat(CompatibilityFilter.ofModule(module, parent)).isEmpty();
    }

    private static CompatibilityFilter filter(List<String> includes, List<String> excludes, boolean exclusively) {
        return new CompatibilityFilter(includes, excludes, exclusively);
    }

    private static Path write(Path file, String content) throws IOException {
        return Files.writeString(file, content);
    }
}
