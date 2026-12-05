package be.appify.prefab.apiboundary;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/** Proves that the boundary rules can fail, using fixtures that break them on purpose. */
class BoundaryRulesTest {
    private static final String FIXTURE = "be.appify.prefab.apiboundary.fixture";
    private static JavaClasses fixtures;

    @BeforeAll
    static void importFixtures() {
        fixtures = new ClassFileImporter().importPackages(FIXTURE);
    }

    @Test
    void untieredTypes_givenPublicTypeInUnmarkedPackage_reportsIt() {
        assertThat(BoundaryRules.untieredTypes(fixtures)).containsExactly(FIXTURE + ".untiered.Untiered");
    }

    @Test
    void unclassifiedExtensionTypes_givenApiInterfacesWithoutExactlyOneMarker_reportsThem() {
        assertThat(BoundaryRules.unclassifiedExtensionTypes(fixtures))
                .containsExactly(FIXTURE + ".ContradictoryApi", FIXTURE + ".GenericLeak", FIXTURE + ".UnclassifiedSpi");
    }

    @Test
    void misplacedClassifications_givenMarkerOnConcreteClass_reportsIt() {
        assertThat(BoundaryRules.misplacedClassifications(fixtures))
                .containsExactly(FIXTURE + ".MisplacedClassification");
    }

    @Test
    void openConcreteClasses_givenSubclassableApiClasses_reportsThemButNotFinalAbstractExceptionOrNonConstructible() {
        assertThat(BoundaryRules.openConcreteClasses(fixtures))
                .containsExactly(FIXTURE + ".CleanApi", FIXTURE + ".LeakyApi");
    }

    @Test
    void annotationsWithoutTargetOrRetention_givenIncompleteAnnotations_reportsThemButNotCompleteOnes() {
        assertThat(BoundaryRules.annotationsWithoutTargetOrRetention(fixtures))
                .containsExactly(FIXTURE + ".NoRetentionAnnotation", FIXTURE + ".NoTargetAnnotation");
    }

    @Test
    void signatureViolations_givenApiTypeLeakingNonApiTypes_reportsEachLeak() {
        var violations = BoundaryRules.signatureViolations(fixtures);

        assertThat(violations)
                .anyMatch(v -> v.contains("LeakyApi extends/implements exposes " + FIXTURE + ".InternalHelper (INTERNAL)"))
                .anyMatch(v -> v.contains("LeakyApi.helper()") && v.contains("InternalHelper"))
                .anyMatch(v -> v.contains("LeakyApi.accept(") && v.contains("InternalHelper"))
                .anyMatch(v -> v.contains("LeakyApi.support") && v.contains("SupportHelper (GENERATED_CODE_SUPPORT)"));
    }

    @Test
    void signatureViolations_givenLeakThroughTypeArgumentsAndBounds_reportsEachLeak() {
        var violations = BoundaryRules.signatureViolations(fixtures);

        assertThat(violations)
                .anyMatch(v -> v.contains("GenericLeak extends/implements exposes " + FIXTURE + ".InternalHelper"))
                .anyMatch(v -> v.contains("GenericLeak type parameter exposes " + FIXTURE + ".InternalHelper"))
                .anyMatch(v -> v.contains("LeakyApi.bounded()") && v.contains("SupportHelper (GENERATED_CODE_SUPPORT)"));
    }

    @Test
    void signatureViolations_givenCleanApiAndNonVisibleMembers_reportsNothingForThem() {
        var violations = BoundaryRules.signatureViolations(fixtures);

        assertThat(violations).noneMatch(v -> v.contains("CleanApi")).noneMatch(v -> v.contains("packagePrivate"));
    }

    @Test
    void signatureViolations_givenInternalMemberOfApiType_doesNotReportIt() {
        var violations = BoundaryRules.signatureViolations(fixtures);

        assertThat(violations).noneMatch(v -> v.contains("helperForPrefabModules"));
    }

    @Test
    void pluginDependencies_givenInternalTypeAndInternalMember_reportsBoth() {
        var rules = pluginDependencyRules(Map.of());

        assertThat(rules.violations())
                .hasSize(2)
                .anyMatch(v -> v.contains("DependentPlugin depends on internal " + FIXTURE + ".InternalHelper"))
                .anyMatch(v -> v.contains("DependentPlugin depends on internal " + FIXTURE
                        + ".CleanApi.helperForPrefabModules()"));
    }

    @Test
    void pluginDependencies_givenExceptionsForBoth_reportsNothingAndNoStaleException() {
        var rules = pluginDependencyRules(Map.of(
                FIXTURE + ".InternalHelper", "the fixture needs it",
                FIXTURE + ".CleanApi#helperForPrefabModules", "the fixture needs it too"));

        assertThat(rules.violations()).isEmpty();
        assertThat(rules.staleExceptions()).isEmpty();
    }

    @Test
    void pluginDependencies_givenExceptionNobodyUses_reportsItAsStale() {
        var rules = pluginDependencyRules(Map.of(FIXTURE + ".SupportHelper", "left over"));

        assertThat(rules.staleExceptions()).containsExactly(FIXTURE + ".SupportHelper");
    }

    @Test
    void referenceScan_givenImportOfInternalType_reportsIt(@TempDir Path directory) throws IOException {
        var source = directory.resolve("Example.java");
        Files.writeString(source, """
                package example;

                import %1$s.CleanApi;
                import %1$s.InternalHelper;
                import %1$s.SupportHelper;
                """.formatted(FIXTURE));

        var violations = new ReferenceScan(fixtures).violations(Stream.of(source), directory);

        assertThat(violations).containsExactly(
                "Example.java refers to " + FIXTURE + ".InternalHelper, which is INTERNAL",
                "Example.java refers to " + FIXTURE + ".SupportHelper, which is GENERATED_CODE_SUPPORT");
    }

    @Test
    void referenceScan_givenBacktickedInternalName_reportsItInDocumentation(@TempDir Path directory) throws IOException {
        var doc = directory.resolve("recipe.md");
        Files.writeString(doc, "Use `CleanApi` and never `InternalHelper`.\n");

        var violations = new ReferenceScan(fixtures).violations(Stream.of(doc), directory);

        assertThat(violations).containsExactly("recipe.md names `InternalHelper`, which is not application-facing");
    }

    private static PluginDependencyRules pluginDependencyRules(Map<String, String> exceptions) {
        var module = fixtures.that(DescribedPredicate.describe("in the plugin module",
                type -> type.getPackageName().equals(FIXTURE + ".pluginmodule")));
        var processor = fixtures.that(DescribedPredicate.describe("not in the plugin module",
                type -> !type.getPackageName().equals(FIXTURE + ".pluginmodule")));
        return new PluginDependencyRules(processor, module, exceptions);
    }
}
