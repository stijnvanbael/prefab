package be.appify.prefab.apiboundary;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
}
