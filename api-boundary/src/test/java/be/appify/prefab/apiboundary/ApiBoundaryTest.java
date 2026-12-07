package be.appify.prefab.apiboundary;

import be.appify.prefab.core.annotations.ScreenField;
import be.appify.prefab.test.conformance.AvroConformanceFixture;
import be.appify.prefab.test.conformance.EventConformanceConditions;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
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
                        "be.appify.prefab.security", "be.appify.prefab.streams.kafka")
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
    void eventConformanceHelpersAreGeneratedCodeSupport() {
        for (var type : List.of(AvroConformanceFixture.class, EventConformanceConditions.class)) {
            assertThat(Tiers.of(RuntimeArtifacts.classes().get(type.getName())))
                    .as(type.getName())
                    .isEqualTo(Tier.GENERATED_CODE_SUPPORT);
        }
    }

    @Test
    void everyApiInterfaceAndAbstractClassIsClassified() {
        assertThat(BoundaryRules.unclassifiedExtensionTypes(RuntimeArtifacts.classes()))
                .as("API interfaces and abstract classes without exactly one of @Implementable (applications may "
                        + "implement it; minor releases add only default methods) and @CallOnly (only Prefab "
                        + "implements it; minor releases may add abstract methods)")
                .isEmpty();
    }

    @Test
    void classificationMarkersSitOnlyOnApiInterfacesAndAbstractClasses() {
        assertThat(BoundaryRules.misplacedClassifications(RuntimeArtifacts.classes())).isEmpty();
    }

    @Test
    void concreteApiClassesAreFinal() {
        var open = BoundaryRules.openConcreteClasses(RuntimeArtifacts.classes());

        assertThat(open).as("concrete API classes that applications could subclass; make them final, or abstract and "
                        + "@Implementable when subclassing is an intended extension point")
                .isEmpty();
    }

    @Test
    void everyApiAnnotationDeclaresTargetAndRetention() {
        assertThat(BoundaryRules.annotationsWithoutTargetOrRetention(RuntimeArtifacts.classes()))
                .as("application-facing annotations without an explicit @Target or @Retention; an annotation that "
                        + "only configures another one declares @Target({})")
                .isEmpty();
    }

    @Test
    void thymeleafFrontendIsIncubating() {
        var notIncubating = RuntimeArtifacts.classes().stream()
                .filter(RuntimeArtifacts::isPublicType)
                .filter(type -> type.getPackageName().startsWith("be.appify.prefab.thymeleaf")
                        || type.getPackageName().startsWith("be.appify.prefab.processor.thymeleaf")
                        || type.isEquivalentTo(ScreenField.class))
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

    @Test
    void coreHoldsNoMessagingPlatformRuntime() {
        var core = RuntimeArtifacts.classesOf("core");

        assertThat(core).as("prefab-core classes").isNotEmpty();
        noClasses().should().resideInAnyPackage("be.appify.prefab.kafka..", "be.appify.prefab.pubsub..",
                        "be.appify.prefab.sns..")
                .as("prefab-core has no Kafka, Pub/Sub or SNS/SQS runtime packages (TASK-447)")
                .check(core);
        noClasses().should().dependOnClassesThat().resideInAnyPackage(
                        "org.apache.kafka..", "org.springframework.kafka..", "org.springframework.boot.kafka..",
                        "com.google.cloud.spring..", "com.google.cloud.pubsub..", "io.awspring..",
                        "software.amazon.awssdk..")
                .as("prefab-core does not use the client libraries of a messaging platform (decision-020, rule 3)")
                .check(core);
    }

    @Test
    void messagingPlatformRuntimesAreIndependentOfEachOther() {
        var kafka = RuntimeArtifacts.classesOf("kafka");
        var pubsub = RuntimeArtifacts.classesOf("pubsub");
        var sns = RuntimeArtifacts.classesOf("sns-sqs");

        assertThat(kafka).as("prefab-kafka classes").isNotEmpty();
        assertThat(pubsub).as("prefab-pubsub classes").isNotEmpty();
        assertThat(sns).as("prefab-sns-sqs classes").isNotEmpty();
        noClasses().should().dependOnClassesThat().resideInAnyPackage("be.appify.prefab.pubsub..",
                "be.appify.prefab.sns..").check(kafka);
        noClasses().should().dependOnClassesThat().resideInAnyPackage("be.appify.prefab.kafka..",
                "be.appify.prefab.sns..").check(pubsub);
        noClasses().should().dependOnClassesThat().resideInAnyPackage("be.appify.prefab.kafka..",
                "be.appify.prefab.pubsub..").check(sns);
    }

    @Test
    void onlyCoreOwnsTheCorePackages() {
        // prefab-rest still holds core.annotations, core.binary and core.stream until TASK-467 moves them
        var outsideCore = RuntimeArtifacts.classes().that(DescribedPredicate.describe("not in prefab-core or prefab-rest",
                type -> type.getSource()
                        .flatMap(source -> ArtifactLocations.artifactOf(source.getUri()))
                        .filter(artifact -> !artifact.equals("core") && !artifact.equals("rest"))
                        .isPresent()));

        assertThat(outsideCore).as("classes of the other runtime artifacts").isNotEmpty();
        noClasses().should().resideInAPackage("be.appify.prefab.core..")
                .as("only prefab-core owns be.appify.prefab.core packages (TASK-464)")
                .check(outsideCore);
    }
}
