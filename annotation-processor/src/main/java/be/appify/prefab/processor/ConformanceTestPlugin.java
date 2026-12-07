package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.api.PrefabInternal;
import be.appify.prefab.core.domain.EventType;
import be.appify.prefab.core.domain.TypedEvent;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.processor.event.EventBindings;
import be.appify.prefab.processor.format.EventFormats;
import be.appify.prefab.processor.format.SerializationFormatPlugin;
import be.appify.prefab.processor.operation.AggregateOperations;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Generates event serialization checks and delegates frontend conformance checks.
 */
@PrefabInternal
public final class ConformanceTestPlugin implements PrefabPlugin {
    private static final ClassName INTEGRATION_TEST =
            ClassName.get("be.appify.prefab.test", "IntegrationTest");
    private static final ClassName TEST_PROPERTY_SOURCE =
            ClassName.get("org.springframework.test.context", "TestPropertySource");
    private static final ClassName ASSERTIONS = ClassName.get("org.assertj.core.api", "Assertions");
    private static final ClassName JUNIT_TEST = ClassName.get("org.junit.jupiter.api", "Test");
    private static final ClassName ENABLED_IF = ClassName.get("org.junit.jupiter.api.condition", "EnabledIf");
    private static final ClassName DISABLED = ClassName.get("org.junit.jupiter.api", "Disabled");
    private static final ClassName MESSAGE_CODEC =
            ClassName.get("be.appify.prefab.test.inmemory.messaging", "MessageCodec");
    private static final String CONDITIONS = "be.appify.prefab.test.conformance.EventConformanceConditions#";

    private PrefabContext context;
    private TestJavaFileWriter writer;
    private final Set<String> writtenTests = new HashSet<>();

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
        writer = new TestJavaFileWriter(context, null);
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> manifests) {
        writeAdditionalFiles(manifests, List.of());
    }

    @Override
    public void writeAdditionalFiles(
            List<AggregateManifest> manifests, List<PolymorphicAggregateManifest> polymorphicManifests) {
        if (context.processingEnvironment().getElementUtils().getTypeElement(INTEGRATION_TEST.canonicalName()) == null
                && writer.getRootPath().isEmpty()) {
            return;
        }
        var frontends = context.frontends();
        if (!frontends.plugins().isEmpty()) {
            var operations = Stream.concat(
                    manifests.stream().filter(manifest ->
                                    manifest.type().asElement().getAnnotation(Aggregate.class).conformanceTest())
                            .map(AggregateOperations::of),
                    polymorphicManifests.stream().filter(manifest ->
                                    manifest.type().asElement().getAnnotation(Aggregate.class).conformanceTest())
                            .map(AggregateOperations::of)).toList();
            frontends.plugins().forEach(frontend ->
                    frontend.writeConformanceTests(frontends.exposedBy(frontend, operations)));
        }
        context.eventElements().forEach(this::writeEventTests);
    }

    private void writeEventTests(TypeElement eventElement) {
        for (var binding : EventBindings.typesOf(eventElement, context).toList()) {
            var event = EventBindings.annotationFor(binding);
            if (!event.conformanceTest() || binding.supertypeWithAnnotation(Avsc.class)
                    .map(contract -> !EventBindings.annotationFor(contract).conformanceTest()).orElse(false)) {
                continue;
            }
            var payloadTypes = binding.isSealed()
                    ? binding.permittedSubtypes().stream().filter(TypeManifest::isRecord).toList()
                    : binding.isRecord() ? List.of(binding) : List.<TypeManifest>of();
            if (payloadTypes.isEmpty()) {
                continue;
            }
            var identity = binding.asTypeName().toString() + ":events";
            if (!writtenTests.add(identity)) {
                continue;
            }
            var tests = new EventTests(binding, event, payloadTypes, eventElement);
            writeEventTest(tests);
            writeStandaloneEventTest(tests);
        }
    }

    private void writeEventTest(EventTests tests) {
        var binding = tests.binding();
        var testName = binding.simpleName().replace(".", "") + EventBindings.suffix(binding)
                + "EventConformanceTest";
        var type = TypeSpec.classBuilder(testName)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(INTEGRATION_TEST)
                .addAnnotation(enabledIf("hasApplication", "No Spring Boot application is available; "
                        + "the standalone format test runs instead"))
                .addAnnotation(inMemoryTestProperty())
                .addField(FieldSpec.builder(ParameterizedTypeName.get(ClassName.get(List.class), MESSAGE_CODEC),
                                "codecs", Modifier.PRIVATE)
                        .addAnnotation(AnnotationSpec.builder(Autowired.class)
                                .addMember("required", "false")
                                .build())
                        .initializer("$T.of()", List.class)
                        .build());
        int index = 0;
        for (var payloadType : tests.payloadTypes()) {
            for (var topic : tests.event().topic()) {
                type.addMethod(eventRoundTripTest(new EventTestCase(binding, payloadType, topic, index++)));
            }
        }
        writer.setPreferredElement(tests.originatingElement());
        writer.writeFile(binding.packageName(), testName, type.build());
    }

    private void writeStandaloneEventTest(EventTests tests) {
        var binding = tests.binding();
        var format = EventFormats.formatOf(binding, context);
        var testName = binding.simpleName().replace(".", "") + EventBindings.suffix(binding)
                + "EventFormatConformanceTest";
        var type = TypeSpec.classBuilder(testName)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(enabledIf("hasNoApplication", "The application platform conformance test runs instead"));
        var plugin = context.plugins().stream()
                .filter(SerializationFormatPlugin.class::isInstance)
                .map(SerializationFormatPlugin.class::cast)
                .filter(candidate -> candidate.formatType().getName().equals(format))
                .filter(candidate -> !candidate.requiresMetadata())
                .findFirst();
        var fixtures = tests.payloadTypes().stream()
                .map(payload -> plugin.flatMap(candidate -> candidate.conformanceFixture(payload)))
                .toList();
        if (fixtures.stream().anyMatch(Optional::isEmpty)) {
            type.addAnnotation(AnnotationSpec.builder(DISABLED)
                            .addMember("value", "$S", "No standalone conformance fixture for " + format
                                    + "; run the platform conformance test in an application")
                            .build())
                    .addMethod(MethodSpec.methodBuilder("standaloneFormatUnavailable")
                            .addModifiers(Modifier.PUBLIC)
                            .addAnnotation(JUNIT_TEST)
                            .build());
        } else {
            var index = 0;
            for (var payloadIndex = 0; payloadIndex < tests.payloadTypes().size(); payloadIndex++) {
                var payload = tests.payloadTypes().get(payloadIndex);
                var fixture = fixtures.get(payloadIndex).orElseThrow();
                for (var topic : tests.event().topic()) {
                    type.addMethod(standaloneRoundTripTest(new EventTestCase(binding, payload, topic, index++), fixture));
                }
            }
        }
        writer.setPreferredElement(tests.originatingElement());
        writer.writeFile(binding.packageName(), testName, type.build());
    }

    private static AnnotationSpec enabledIf(String method, String reason) {
        return AnnotationSpec.builder(ENABLED_IF)
                .addMember("value", "$S", CONDITIONS + method)
                .addMember("disabledReason", "$S", reason)
                .build();
    }

    private static AnnotationSpec inMemoryTestProperty() {
        return AnnotationSpec.builder(TEST_PROPERTY_SOURCE)
                .addMember("properties", "$S", "prefab.test.containers=false")
                .build();
    }

    private MethodSpec eventRoundTripTest(EventTestCase test) {
        var type = typeName(test.binding());
        var method = roundTripMethod(test);
        method.addStatement("var codec = codecs.stream().filter(candidate -> candidate.supports(new $T<$T>() {}))"
                        + ".findFirst().orElseThrow(() -> new $T($S))",
                EventType.class, type, IllegalStateException.class,
                "No platform MessageCodec registered for event " + test.binding().simpleName())
                .addStatement("var actual = codec.encode($S, $L).decode()", test.topic(), publication(test));
        return addComparison(method, test, "platform serializer").build();
    }

    private MethodSpec standaloneRoundTripTest(
            EventTestCase test, SerializationFormatPlugin.ConformanceFixture fixture
    ) {
        var type = typeName(test.binding());
        var target = test.binding().parameters().isEmpty()
                ? CodeBlock.of("$T.of($T.class)", SerializationFormat.Target.class,
                        typeName(fixture.decodeAsPayload() ? test.payload() : test.binding()))
                : CodeBlock.of("$T.of(new $T<$T>() {})", SerializationFormat.Target.class, EventType.class, type);
        var method = roundTripMethod(test)
                .addStatement("var format = $L", fixture.format())
                .addStatement("var wire = $T.state()", Wire.class)
                .addStatement("var encoded = format.encode(new $T($S, $L, wire))",
                        SerializationFormat.EncodeContext.class, test.topic(), publication(test))
                .addStatement("var actual = format.decode(new $T($S, encoded.payload(), encoded.metadata(), "
                                + "$T.empty(), $L, wire))",
                        SerializationFormat.DecodeContext.class, test.topic(), Optional.class, target);
        return addComparison(method, test, "standalone format").build();
    }

    private static MethodSpec.Builder roundTripMethod(EventTestCase test) {
        var simpleName = test.payload().simpleName().replace(".", "");
        var suffix = EventBindings.suffix(test.payload());
        var motherName = ClassName.get(test.payload().packageName(), simpleName + suffix + "Mother");
        var factory = "create" + capitalize(simpleName) + suffix;
        return MethodSpec.methodBuilder("roundTrips" + capitalize(simpleName) + "OnTopic" + test.index())
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(JUNIT_TEST)
                .addException(Exception.class)
                .addStatement("$T expected = $T.$N()", typeName(test.payload()), motherName, factory);
    }

    private static CodeBlock publication(EventTestCase test) {
        return test.binding().parameters().isEmpty()
                ? CodeBlock.of("expected")
                : CodeBlock.of("new $T<>(new $T<$T>() {}, expected)", TypedEvent.class, EventType.class,
                        typeName(test.binding()));
    }

    private static MethodSpec.Builder addComparison(MethodSpec.Builder method, EventTestCase test, String serializer) {
        return method.addStatement("$T.assertThat(actual).as($S).isInstanceOf(expected.getClass())"
                        + ".usingRecursiveComparison().withComparatorForType($T::compareTo, $T.class)"
                        + ".isEqualTo(expected)",
                ASSERTIONS, "Event %s should round-trip through the %s on topic %s"
                        .formatted(test.binding().simpleName(), serializer, test.topic()),
                BigDecimal.class, BigDecimal.class);
    }

    private record EventTests(
            TypeManifest binding, Event event, List<TypeManifest> payloadTypes, TypeElement originatingElement
    ) {
    }

    private record EventTestCase(TypeManifest binding, TypeManifest payload, String topic, int index) {
    }

    private static TypeName typeName(TypeManifest type) {
        var typeElement = type.asElement();
        var className = className(typeElement);
        if (type.parameters().isEmpty()) {
            return className;
        }
        return ParameterizedTypeName.get(className,
                type.parameters().stream().map(TypeManifest::asTypeName).toArray(TypeName[]::new));
    }

    private static ClassName className(TypeElement element) {
        if (element.getEnclosingElement() instanceof TypeElement enclosingType) {
            return className(enclosingType).nestedClass(element.getSimpleName().toString());
        }
        var packageName = element.getEnclosingElement() instanceof PackageElement packageElement
                ? packageElement.getQualifiedName().toString()
                : "";
        return ClassName.get(packageName, element.getSimpleName().toString());
    }

    private static String capitalize(String value) {
        if (value.isEmpty()) {
            return value;
        }
        return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
    }
}
