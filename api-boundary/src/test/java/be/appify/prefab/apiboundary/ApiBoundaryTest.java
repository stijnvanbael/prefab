package be.appify.prefab.apiboundary;

import com.tngtech.archunit.core.domain.JavaClass;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Applies the boundary rules of decision-020 to the published runtime artifacts. */
class ApiBoundaryTest {

    @Test
    void importsAllRuntimeArtifacts() {
        var packages = RuntimeArtifacts.classes().stream().map(JavaClass::getPackageName).toList();

        assertThat(packages)
                .contains("be.appify.prefab.core.annotations", "be.appify.prefab.rest", "be.appify.prefab.test", "be.appify.prefab.streams",
                        "be.appify.prefab.thymeleaf", "be.appify.prefab.postgres.spring", "be.appify.prefab.avro.format",
                        "be.appify.prefab.mongodb.spring", "be.appify.prefab.openapi", "be.appify.prefab.asyncapi",
                        "be.appify.prefab.core.security", "be.appify.prefab.streams.kafka")
                .noneMatch(name -> name.startsWith("be.appify.prefab.processor.")
                        && !name.startsWith("be.appify.prefab.processor.thymeleaf"));
    }

    @Test
    void everyPublicTypeHasATier() {
        assertThat(BoundaryRules.untieredTypes(RuntimeArtifacts.classes()))
                .as("public types without a tier marker; mark the package (package-info.java) or the type with one of "
                        + "@PrefabApi, @GeneratedCodeSupport, @Incubating or @PrefabInternal")
                .isEmpty();
    }

    @Test
    void thymeleafFrontendIsIncubating() {
        var notIncubating = RuntimeArtifacts.classes().stream()
                .filter(RuntimeArtifacts::isPublicType)
                .filter(type -> type.getPackageName().startsWith("be.appify.prefab.thymeleaf")
                        || type.getPackageName().startsWith("be.appify.prefab.processor.thymeleaf"))
                .filter(type -> Tiers.of(type) != Tier.INCUBATING)
                .map(JavaClass::getName)
                .toList();

        assertThat(notIncubating).isEmpty();
    }

    @Test
    void publicSignaturesExposeOnlyTypesOfAnAllowedTier() {
        assertThat(BoundaryRules.signatureViolations(RuntimeArtifacts.classes()))
                .as("API, incubating and generated-code support signatures must not expose a type of a tier that "
                        + "their callers may not use")
                .isEmpty();
    }
}
