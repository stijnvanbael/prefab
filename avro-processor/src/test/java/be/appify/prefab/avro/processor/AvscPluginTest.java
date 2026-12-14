package be.appify.prefab.avro.processor;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.JavaFileObjects;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.avro.processor.ProcessorTestUtil.classpathOptionsWith;
import static be.appify.prefab.avro.processor.ProcessorTestUtil.compileDependencyClasspath;
import static be.appify.prefab.avro.processor.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.junit.jupiter.api.Assertions.assertFalse;
import javax.tools.StandardLocation;

class AvscPluginTest {

    @Test
    void byReferenceHandlerAcceptsGeneratedEventWithCopyBuilder() {
        var aggregate = JavaFileObjects.forSourceString("event.avsc.Meter", """
                package event.avsc;
                import be.appify.prefab.core.annotations.*;
                import be.appify.prefab.processor.assertion.AssertionPlugin;
                import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
                import be.appify.prefab.processor.mother.MotherPlugin;
                @Aggregate
                @Generate(plugin = MotherPlugin.class, enabled = false)
                @Generate(plugin = AssertionPlugin.class, enabled = false)
                @Generate(plugin = DbMigrationPlugin.class, enabled = false)
                public record Meter(@org.springframework.data.annotation.Id String id) {
                    @EventHandler
                    @ByReference(property = "name")
                    public void onChange(SimpleAvscEvent event) {}
                }
                """);
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/simple/source/SimpleAvsc.java"), aggregate);
        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("event.avsc.application.MeterService")
                .contentsAsUtf8String().contains("meterRepository.findById(event.name())");
    }

    @Test
    void eventNestedAndUnionCopyBuildersAreUsable() {
        var client = JavaFileObjects.forSourceString("event.avsc.scalarunion.CopyClient", """
                package event.avsc.scalarunion;
                class CopyClient {
                    ScalarUnionAvscEvent copy(ScalarUnionAvscEvent value) {
                        return value.toBuilder().setId("changed").build();
                    }
                    ScalarUnionItem copy(ScalarUnionItem value) {
                        return value.toBuilder().setName("changed").build();
                    }
                    ExactValueDouble copy(ExactValueDouble value) {
                        return value.toBuilder().setValue(2.0).build();
                    }
                }
                """);
        var compilation = javac().withOptions("-Aprefab.builder.setterPrefix=set")
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/scalarunion/source/ScalarUnionAvsc.java"), client);
        assertThat(compilation).succeeded();
    }

    public static final com.google.testing.compile.Compilation nullableCompilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("event/avsc/nullable/source/NullableAvsc.java"));
    public static final com.google.testing.compile.Compilation simpleCompilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("event/avsc/simple/source/SimpleAvsc.java"));
    public static final com.google.testing.compile.Compilation multiCompilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("event/avsc/multi/source/MultiAvsc.java"));
    public static final com.google.testing.compile.Compilation syntheticKeyCompilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("event/avsc/synthetickey/source/SyntheticKeyAvsc.java"));
    public static final com.google.testing.compile.Compilation nonprimitiveCompilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("event/avsc/nonprimitive/source/NonPrimitiveAvsc.java"));
    public static final com.google.testing.compile.Compilation decimalCompilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("event/avsc/decimal/source/DecimalAvsc.java"));
    public static final com.google.testing.compile.Compilation uuidCompilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("event/avsc/uuid/source/UuidAvsc.java"));

    @Test
    void uuidLogicalTypeAvscEvent() {
        assertThat(uuidCompilation).succeeded();
        assertThat(uuidCompilation).generatedSourceFile("event.avsc.uuid.UuidAvscEvent")
                .contentsAsUtf8String()
                .contains("UUID id");
        assertThat(uuidCompilation).generatedSourceFile("event.avsc.uuid.UuidAvscEvent")
                .contentsAsUtf8String()
                .contains("UUID parentId");
    }

    @Test
    void simpleAvscEvent() {
        assertThat(simpleCompilation).succeeded();
        assertThat(simpleCompilation).generatedSourceFile("event.avsc.SimpleAvscEvent")
                .contentsAsUtf8String()
                .contains("@Event(");
        assertThat(simpleCompilation).generatedSourceFile("event.avsc.SimpleAvscEvent")
                .contentsAsUtf8String()
                .contains("topic = \"simple-avsc\"");
        assertThat(simpleCompilation).generatedSourceFile("event.avsc.SimpleAvscEvent")
                .contentsAsUtf8String()
                .contains("format = AvroFormat.class");
        assertThat(simpleCompilation).generatedSourceFile("event.avsc.SimpleAvscEvent")
                .contentsAsUtf8String()
                .contains("namespace = \"event.avsc\"");
        assertThat(simpleCompilation).generatedSourceFile("event.avsc.SimpleAvscEvent")
                .contentsAsUtf8String()
                .contains("String name");
        assertThat(simpleCompilation).generatedSourceFile("event.avsc.SimpleAvscEvent")
                .contentsAsUtf8String()
                .contains("int age");
        assertThat(simpleCompilation).generatedSourceFile("event.avsc.SimpleAvscEvent")
                .contentsAsUtf8String()
                .contains("double score");
        assertThat(simpleCompilation).generatedSourceFile("event.avsc.SimpleAvscEvent")
                .contentsAsUtf8String()
                .contains("boolean active");
        assertThat(simpleCompilation).generatedSourceFile("event.avsc.SimpleAvscEvent")
                .contentsAsUtf8String()
                .contains("implements SimpleAvsc");
    }

    @Test
    void nonPrimitiveAvscEvent() {
        assertThat(nonprimitiveCompilation).succeeded();
        assertThat(nonprimitiveCompilation).generatedSourceFile("event.avsc.NonPrimitiveAvscEvent")
                .contentsAsUtf8String()
                .contains("Instant timestamp");
        assertThat(nonprimitiveCompilation).generatedSourceFile("event.avsc.NonPrimitiveAvscEvent")
                .contentsAsUtf8String()
                .contains("LocalDate date");
        assertThat(nonprimitiveCompilation).generatedSourceFile("event.avsc.NonPrimitiveAvscEvent")
                .contentsAsUtf8String()
                .contains("Duration duration");
    }

    @Test
    void decimalLogicalTypeAvscEvent() {
        assertThat(decimalCompilation).succeeded();
        assertThat(decimalCompilation).generatedSourceFile("event.avsc.decimal.DecimalAvscEvent")
                .contentsAsUtf8String()
                .contains("BigDecimal amount");
        assertThat(decimalCompilation).generatedSourceFile("event.avsc.decimal.DecimalAvscEvent")
                .contentsAsUtf8String()
                .contains("BigDecimal optionalAmount");
        assertThat(decimalCompilation).generatedSourceFile("event.avsc.decimal.DecimalAvscEvent")
                .contentsAsUtf8String()
                .contains("List<BigDecimal> amounts");
    }

    @Test
    void decimalLogicalTypeConvertersUseSchemaAwareConversions() {
        assertThat(decimalCompilation).succeeded();
        assertThat(decimalCompilation)
                .generatedSourceFile("event.avsc.decimal.infrastructure.avro.DecimalAvscEventToGenericRecordConverter")
                .contentsAsUtf8String()
                .contains("SchemaSupport.toDecimalAvro(");
        assertThat(decimalCompilation)
                .generatedSourceFile("event.avsc.decimal.infrastructure.avro.GenericRecordToDecimalAvscEventConverter")
                .contentsAsUtf8String()
                .contains("SchemaSupport.fromDecimalAvro(");
        assertThat(decimalCompilation)
                .generatedSourceFile("event.avsc.decimal.infrastructure.avro.GenericRecordToDecimalAvscEventConverter")
                .contentsAsUtf8String()
                .contains("SchemaSupport.getFieldSchema(genericRecord, \"amount\")");
    }

    @Test
    void nullableAvscEventSchemaFactoryLoadsSchemaFromAvscFile() {
        assertThat(nullableCompilation).succeeded();
        assertThat(nullableCompilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.NullableAvscEventSchemaFactory")
                .contentsAsUtf8String()
                .contains("loadExpectedSchema()");
        assertThat(nullableCompilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.NullableAvscEventSchemaFactory")
                .contentsAsUtf8String()
                .contains("getResourceAsStream(\"event/avsc/nullable/source/NullableAvscEvent.avsc\")");
    }

    @Test
    void nullableAvscEvent() {
        assertThat(nullableCompilation).succeeded();
        assertThat(nullableCompilation).generatedSourceFile("event.avsc.NullableAvscEvent")
                .contentsAsUtf8String()
                .contains("String id");
        assertThat(nullableCompilation).generatedSourceFile("event.avsc.NullableAvscEvent")
                .contentsAsUtf8String()
                .contains("String name");
        assertThat(nullableCompilation).generatedSourceFile("event.avsc.NullableAvscEvent")
                .contentsAsUtf8String()
                .contains("@Nullable");
        assertThat(nullableCompilation).generatedSourceFile("event.avsc.NullableAvscEvent")
                .contentsAsUtf8String()
                .contains("import org.jspecify.annotations.Nullable;");
        assertThat(nullableCompilation).generatedSourceFile("event.avsc.NullableAvscEvent")
                .contentsAsUtf8String()
                .contains("String description");
    }

    @Test
    void arrayAvscEvent() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/array/source/ArrayAvsc.java"));
        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("event.avsc.ArrayAvscEvent")
                .contentsAsUtf8String()
                .contains("String id");
        assertThat(compilation).generatedSourceFile("event.avsc.ArrayAvscEvent")
                .contentsAsUtf8String()
                .contains("List<String> tags");
        assertThat(compilation).generatedSourceFile("event.avsc.ArrayAvscEvent")
                .contentsAsUtf8String()
                .contains("implements ArrayAvsc");
    }

    @Test
    void interfaceNameCollidingWithRecordNameReportsError() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/array/source/ArrayAvscEvent.java"));
        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("conflicts with the contract interface name");
    }

    @Test
    void simpleAvscEventGeneratesSchemaFactory() {
        assertThat(simpleCompilation).succeeded();
        assertThat(simpleCompilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.SimpleAvscEventSchemaFactory")
                .contentsAsUtf8String()
                .contains("loadExpectedSchema()");
        assertThat(simpleCompilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.SimpleAvscEventSchemaFactory")
                .contentsAsUtf8String()
                .contains("Schema.Parser().parse(stream)");
        assertThat(simpleCompilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.SimpleAvscEventToGenericRecordConverter")
                .isNotNull();
        assertThat(simpleCompilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.SimpleAvscToGenericRecordConverter")
                .isNotNull();
        assertThat(simpleCompilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.GenericRecordToSimpleAvscEventConverter")
                .isNotNull();
        assertThat(simpleCompilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.GenericRecordToSimpleAvscConverter")
                .isNotNull();
    }

    @Test
    void multiPathAvscSchemaFactoriesLoadFromCorrectAvscFiles() {
        assertThat(multiCompilation).succeeded();
        assertThat(multiCompilation)
                .generatedSourceFile("event.avsc.multi.infrastructure.avro.MultiAvscEventASchemaFactory")
                .contentsAsUtf8String()
                .contains("loadExpectedSchema()");
        assertThat(multiCompilation)
                .generatedSourceFile("event.avsc.multi.infrastructure.avro.MultiAvscEventBSchemaFactory")
                .contentsAsUtf8String()
                .contains("loadExpectedSchema()");
        assertThat(multiCompilation)
                .generatedSourceFile("event.avsc.multi.infrastructure.avro.MultiAvscEventASchemaFactory")
                .contentsAsUtf8String()
                .contains("getResourceAsStream(\"event/avsc/multi/source/MultiAvscEventA.avsc\")");
        assertThat(multiCompilation)
                .generatedSourceFile("event.avsc.multi.infrastructure.avro.MultiAvscEventBSchemaFactory")
                .contentsAsUtf8String()
                .contains("getResourceAsStream(\"event/avsc/multi/source/MultiAvscEventB.avsc\")");
    }

    @Test
    void multiPathAvscGeneratesOneRecordPerSchema() {
        assertThat(multiCompilation).succeeded();
        assertThat(multiCompilation).generatedSourceFile("event.avsc.multi.MultiAvscEventA")
                .contentsAsUtf8String()
                .contains("String id");
        assertThat(multiCompilation).generatedSourceFile("event.avsc.multi.MultiAvscEventA")
                .contentsAsUtf8String()
                .contains("double amount");
        assertThat(multiCompilation).generatedSourceFile("event.avsc.multi.MultiAvscEventA")
                .contentsAsUtf8String()
                .contains("implements MultiAvsc");
        assertThat(multiCompilation).generatedSourceFile("event.avsc.multi.MultiAvscEventB")
                .contentsAsUtf8String()
                .contains("String reference");
        assertThat(multiCompilation).generatedSourceFile("event.avsc.multi.MultiAvscEventB")
                .contentsAsUtf8String()
                .contains("int count");
        assertThat(multiCompilation).generatedSourceFile("event.avsc.multi.MultiAvscEventB")
                .contentsAsUtf8String()
                .contains("implements MultiAvsc");
    }

    @Test
    void filesAttributeSupportsPerSchemaMetadata() {
        assertThat(multiCompilation).succeeded();
        assertThat(multiCompilation).generatedSourceFile("event.avsc.multi.MultiAvscEventA")
                .contentsAsUtf8String()
                .contains("implements MultiAvsc");
        assertThat(multiCompilation).generatedSourceFile("event.avsc.multi.MultiAvscEventB")
                .contentsAsUtf8String()
                .contains("implements MultiAvsc");
    }

    @Test
    void syntheticPartitioningKeyDefaultMethodIsAllowedForAvscContracts() {
        assertThat(syntheticKeyCompilation).succeeded();
        assertThat(syntheticKeyCompilation).generatedSourceFile("event.avsc.synthetic.SyntheticKeyAvscEvent")
                .contentsAsUtf8String()
                .contains("implements SyntheticKeyAvsc");
    }

    @Test
    void avscKeyPropertySuggestsTheClosestSchemaField() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("event.avsc.typo.TypoKeyAvsc", """
                        package event.avsc.typo;
                        import be.appify.prefab.avro.format.AvroFormat;
                        import be.appify.prefab.core.annotations.Avsc;
                        import be.appify.prefab.core.annotations.AvscFile;
                        import be.appify.prefab.core.annotations.Event;
                        @Event(topic = "typo-key", format = AvroFormat.class)
                        @Avsc(files = @AvscFile(path = "event/avsc/simple/source/SimpleAvscEvent.avsc",
                                keyProperty = "acitve"))
                        public interface TypoKeyAvsc {}
                        """));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("required by @Avsc keyProperty. Did you mean 'active'?");
    }

    @Test
    void avscKeyPropertyListsTheSchemaFieldsWhenNoneIsClose() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/invalidkeyproperty/source/InvalidKeyPropertyAvsc.java"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("required by @Avsc keyProperty. "
                + "Valid names: 'name', 'age', 'score', 'active'.");
    }

    @Test
    void avscKeyPropertyMustReferenceExistingSchemaField() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/invalidkeyproperty/source/InvalidKeyPropertyAvsc.java"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("does not define field 'missing' required by @Avsc keyProperty");
    }

    @Test
    void avscSchemaPathMayNotBeDeclaredTwiceAcrossValueAndFiles() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/duplicatepath/source/DuplicatePathAvsc.java"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("declared multiple times on @Avsc");
    }

    @Test
    void sharedPartitioningKeyMethodMustMatchEveryReferencedSchemaField() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/invalidsharedkey/source/InvalidSharedKeyAvsc.java"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("required by the @PartitioningKey method on the @Avsc contract");
    }

    @Test
    void syntheticPartitioningKeyDependenciesMustExistOnEverySchema() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/invalidsynthetickeydependency/source/InvalidSyntheticKeyDependencyAvsc.java"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("missing field 'orderId' required by the shared @Avsc contract method 'orderId()'");
    }

    @Test
    void syntheticPartitioningKeyMustUseSupportedReturnType() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/invalidsynthetickeyreturn/source/InvalidSyntheticKeyReturnAvsc.java"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("must return String or a single-value type backed by String");
    }

    @Test
    void sealedInterfaceWithPermitsReferencingGeneratedTypesCompiles() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/sealed/source/SealedMultiAvsc.java"));
        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("event.avsc.sealed.SealedMultiAvscEventA")
                .contentsAsUtf8String()
                .contains("implements SealedMultiAvsc");
        assertThat(compilation).generatedSourceFile("event.avsc.sealed.SealedMultiAvscEventB")
                .contentsAsUtf8String()
                .contains("implements SealedMultiAvsc");
        assertThat(compilation)
                .generatedSourceFile("event.avsc.sealed.infrastructure.avro.SealedMultiAvscToGenericRecordConverter")
                .isNotNull();
        assertThat(compilation)
                .generatedSourceFile("event.avsc.sealed.infrastructure.avro.GenericRecordToSealedMultiAvscConverter")
                .isNotNull();
    }

    @Test
    void sealedInterfaceCompilesWhenAvscNamespaceDiffersFromContractPackage() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/sealedmismatch/source/SealedMismatchAvsc.java"));
        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("event.avsc.sealedmismatch.OrderUpdated")
                .contentsAsUtf8String()
                .contains("implements SealedMismatchAvsc");
        assertThat(compilation).generatedSourceFile("event.avsc.sealedmismatch.OrderUpdated")
                .contentsAsUtf8String()
                .contains("namespace = \"example.events.v1\"");
        assertThat(compilation)
                .generatedSourceFile("event.avsc.sealedmismatch.infrastructure.avro.OrderUpdatedSchemaFactory")
                .contentsAsUtf8String()
                .contains("OrderUpdated.avsc");
    }

    @Test
    void generatedAvscEventRecordContainsNestedBuilder() {
        assertThat(simpleCompilation).succeeded();
        assertThat(simpleCompilation).generatedSourceFile("event.avsc.SimpleAvscEvent")
                .contentsAsUtf8String()
                .contains("public static class Builder");
        assertThat(simpleCompilation).generatedSourceFile("event.avsc.SimpleAvscEvent")
                .contentsAsUtf8String()
                .contains("public static Builder<?> builder()");
    }

    @Test
    void avscRecordBuilderSupportsListAdders() {
        assertThat(decimalCompilation).succeeded();
        assertThat(decimalCompilation).generatedSourceFile("event.avsc.decimal.DecimalAvscEvent")
                .contentsAsUtf8String()
                .contains("public SELF addAmounts(BigDecimal item)");
    }
    @Test
    void avscEventMotherDelegatesToNestedBuilderNotStandaloneClass() {
        assertThat(simpleCompilation).succeeded();
        // The mother must use the nested Builder from the generated record — no standalone class.
        assertThat(simpleCompilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "event/avsc", "SimpleAvscEventMother.java")
                .contentsAsUtf8String()
                .contains("SimpleAvscEvent.Builder");
        assertFalse(
                simpleCompilation.generatedFiles().stream()
                        .anyMatch(f -> f.toUri().getPath().endsWith("/event/avsc/SimpleAvscEventBuilder.java")),
                "Standalone SimpleAvscEventBuilder must not be generated when an embedded Builder exists"
        );
    }

    @Test
    void nullableNestedRecordWithNullableEnumGeneratesUnionSafeConverters() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/nullablenestedenum/source/NullableNestedEnumAvsc.java"));
        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.NullableNestedEnumAvscEventSchemaFactory")
                .contentsAsUtf8String()
                .contains("loadExpectedSchema()");
        assertThat(compilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.NullableNestedEnumAvscEventSchemaFactory")
                .contentsAsUtf8String()
                .contains("NullableNestedEnumAvscEvent.avsc");

        assertThat(compilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.StatusSchemaFactory")
                .contentsAsUtf8String()
                .doesNotContain("verifySchemaCompatibility(this.schema)");
        assertThat(compilation)
                .generatedSourceFile("event.avsc.Status")
                .contentsAsUtf8String()
                .contains("namespace = \"example.events.v1\"");
        assertThat(compilation)
                .generatedSourceFile("event.avsc.LifecycleState")
                .contentsAsUtf8String()
                .contains("namespace = \"example.events.v1\"");
        assertThat(compilation)
                .generatedSourceFile("event.avsc.InactiveReason")
                .contentsAsUtf8String()
                .contains("namespace = \"example.events.v1\"");
        assertThat(compilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.StatusSchemaFactory")
                .contentsAsUtf8String()
                .contains("example.events.v1");

        assertThat(compilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.NullableNestedEnumAvscEventToGenericRecordConverter")
                .contentsAsUtf8String()
                .contains("genericRecord.put(\"status\", event.status() != null ? statusToGenericRecordConverter.convert(event.status()) : null);");

        assertThat(compilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.StatusToGenericRecordConverter")
                .contentsAsUtf8String()
                .contains("SchemaSupport.enumSchemaOf(schema.getField(\"inactiveReason\").schema())");

        assertThat(compilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.StatusToGenericRecordConverter")
                .contentsAsUtf8String()
                .contains("genericRecord.put(\"inactiveReason\", event.inactiveReason() != null ?");
    }

    @Test
    void nullableSingleValuedNestedRecordUsesRecordBranchInSchemaFactory() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/nullablesinglevaluedrecord/source/NullableSingleValuedRecordAvsc.java"));
        assertThat(compilation).succeeded();

        // The top-level factory loads from AVSC, which preserves Address as a record
        // rather than collapsing it to its single primitive value type.
        assertThat(compilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.NullableSingleValuedRecordAvscEventSchemaFactory")
                .contentsAsUtf8String()
                .contains("loadExpectedSchema()");
    }

    @Test
    void nullableSingleValuedNestedRecordInArrayItemUsesRecordBranchInSchemaFactory() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf(
                        "event/avsc/nullablearraynestedsinglevaluedrecord/source/NullableArrayNestedSingleValuedRecordAvsc.java"));
        assertThat(compilation).succeeded();

        assertThat(compilation)
                .generatedSourceFile("event.avsc.infrastructure.avro.ContactSchemaFactory")
                .contentsAsUtf8String()
                .contains("new Schema.Field(\"address\", SchemaSupport.createNullableSchema(Schema.createRecord(\"Address\", null, \"example.events.v1\", false, List.of(");
    }

    @Test
    void docFieldAnnotationIsPropagatedFromAvscToGeneratedRecord() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/docfield/source/DocFieldAvsc.java"));
        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("event.avsc.DocFieldAvscEvent")
                .contentsAsUtf8String()
                .contains("@Doc(\"Full name of the person\")");
        assertThat(compilation).generatedSourceFile("event.avsc.DocFieldAvscEvent")
                .contentsAsUtf8String()
                .contains("@Doc(\"An event describing a person\")");
        assertThat(compilation).generatedSourceFile("event.avsc.DocFieldAvscEvent")
                .contentsAsUtf8String()
                .contains("String name");
        assertThat(compilation).generatedSourceFile("event.avsc.DocFieldAvscStatus")
                .contentsAsUtf8String()
                .contains("@Doc(\"The status of the person\")");
    }


    @Test
    void scalarUnionFieldGeneratesNestedSealedInterface() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/scalarunion/source/ScalarUnionAvsc.java"));
        assertThat(compilation).succeeded();
        // Top-level event record with List of nested records
        assertThat(compilation).generatedSourceFile("event.avsc.scalarunion.ScalarUnionAvscEvent")
                .contentsAsUtf8String()
                .contains("List<ScalarUnionItem> items");
        assertThat(compilation).generatedSourceFile("event.avsc.scalarunion.ScalarUnionAvscEvent")
                .contentsAsUtf8String().contains("toBuilder()");
        // Nested record with the sealed-interface union field
        assertThat(compilation).generatedSourceFile("event.avsc.scalarunion.ScalarUnionItem")
                .contentsAsUtf8String()
                .contains("ExactValue exactValue");
        assertThat(compilation).generatedSourceFile("event.avsc.scalarunion.ScalarUnionItem")
                .contentsAsUtf8String().contains("toBuilder()");
        // Sealed interface generated from the ["double","string"] union
        assertThat(compilation).generatedSourceFile("event.avsc.scalarunion.ExactValue")
                .contentsAsUtf8String()
                .contains("sealed interface ExactValue");
        // Double branch wrapper
        assertThat(compilation).generatedSourceFile("event.avsc.scalarunion.ExactValueDouble")
                .contentsAsUtf8String()
                .contains("double value");
        assertThat(compilation).generatedSourceFile("event.avsc.scalarunion.ExactValueDouble")
                .contentsAsUtf8String().contains("builder.value = this.value");
        // String branch wrapper
        assertThat(compilation).generatedSourceFile("event.avsc.scalarunion.ExactValueString")
                .contentsAsUtf8String()
                .contains("String value");
        // Schema factory for the union emits a union schema
        assertThat(compilation)
                .generatedSourceFile("event.avsc.scalarunion.infrastructure.avro.ExactValueSchemaFactory")
                .contentsAsUtf8String()
                .contains("Schema.createUnion");
        assertFalse(compilation.generatedSourceFiles().stream()
                .anyMatch(file -> file.toUri().getPath().endsWith("/event/avsc/scalarunion/ExactValueMother.java")));
    }

    @Test
    void scalarUnionFieldWithSampleMatchesPermittedStringBranchInMotherDefaults() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/scalarunionsample/source/ScalarUnionSampleAvsc.java"));
        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "event/avsc/scalarunionsample", "ScalarUnionSampleAvscEventMother.java")
                .contentsAsUtf8String()
                .contains("builder.exactValue(new ExactValueString(\"known-value\"))");
    }

        @Test
    void recordUnionFieldGeneratesSealedInterfaceWithRecordBranches() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/recordunion/source/RecordUnionAvsc.java"));
        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("event.avsc.recordunion.RecordUnionAvscEvent")
                .contentsAsUtf8String().contains("Payload payload");
        assertThat(compilation).generatedSourceFile("event.avsc.recordunion.Payload")
                .contentsAsUtf8String().contains("sealed interface Payload");
        assertThat(compilation).generatedSourceFile("event.avsc.recordunion.PayloadTextPayload")
                .contentsAsUtf8String().contains("TextPayload value");
        assertThat(compilation).generatedSourceFile("event.avsc.recordunion.PayloadNumericPayload")
                .contentsAsUtf8String().contains("NumericPayload value");
        assertThat(compilation).generatedSourceFile("event.avsc.recordunion.TextPayload")
                .contentsAsUtf8String().contains("String content");
        assertThat(compilation).generatedSourceFile("event.avsc.recordunion.NumericPayload")
                .contentsAsUtf8String().contains("double value");
        assertThat(compilation)
                .generatedSourceFile("event.avsc.recordunion.infrastructure.avro.PayloadSchemaFactory")
                .contentsAsUtf8String().contains("Schema.createUnion");
        assertThat(compilation)
                .generatedSourceFile("event.avsc.recordunion.infrastructure.avro.TextPayloadToGenericRecordConverter")
                .isNotNull();
        assertThat(compilation)
                .generatedSourceFile("event.avsc.recordunion.infrastructure.avro.NumericPayloadToGenericRecordConverter")
                .isNotNull();
        assertFalse(compilation.generatedSourceFiles().stream()
                .anyMatch(file -> file.toUri().getPath().endsWith("/event/avsc/recordunion/PayloadMother.java")));
    }
    @Test
    void enumUnionFieldGeneratesSealedInterfaceWithEnumAndStringBranches() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/enumunion/source/EnumUnionAvsc.java"));
        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("event.avsc.enumunion.EnumUnionAvscEvent")
                .contentsAsUtf8String().contains("Status status");
        assertThat(compilation).generatedSourceFile("event.avsc.enumunion.Status")
                .contentsAsUtf8String().contains("sealed interface Status");
        assertThat(compilation).generatedSourceFile("event.avsc.enumunion.StatusAlertLevel")
                .contentsAsUtf8String().contains("AlertLevel value");
        assertThat(compilation).generatedSourceFile("event.avsc.enumunion.StatusString")
                .contentsAsUtf8String().contains("String value");
        assertThat(compilation).generatedSourceFile("event.avsc.enumunion.AlertLevel")
                .contentsAsUtf8String().contains("LOW");
        assertThat(compilation)
                .generatedSourceFile("event.avsc.enumunion.infrastructure.avro.StatusSchemaFactory")
                .contentsAsUtf8String().contains("Schema.createUnion");
    }
    @Test
    void nullableMultiBranchUnionGeneratesNullableAnnotationAndSealedInterface() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/nullablemultibranch/source/NullableMultiBranchAvsc.java"));
        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("event.avsc.nullablemultibranch.NullableMultiBranchAvscEvent")
                .contentsAsUtf8String().contains("@Nullable");
        assertThat(compilation).generatedSourceFile("event.avsc.nullablemultibranch.NullableMultiBranchAvscEvent")
                .contentsAsUtf8String().contains("Result result");
        assertThat(compilation).generatedSourceFile("event.avsc.nullablemultibranch.Result")
                .contentsAsUtf8String().contains("sealed interface Result");
        assertThat(compilation).generatedSourceFile("event.avsc.nullablemultibranch.ResultSuccessResult")
                .contentsAsUtf8String().contains("SuccessResult value");
        assertThat(compilation).generatedSourceFile("event.avsc.nullablemultibranch.ResultFailureResult")
                .contentsAsUtf8String().contains("FailureResult value");
        assertThat(compilation).generatedSourceFile("event.avsc.nullablemultibranch.SuccessResult")
                .contentsAsUtf8String().contains("String message");
        assertThat(compilation).generatedSourceFile("event.avsc.nullablemultibranch.FailureResult")
                .contentsAsUtf8String().contains("String error");
        assertThat(compilation)
                .generatedSourceFile("event.avsc.nullablemultibranch.infrastructure.avro.ResultSchemaFactory")
                .contentsAsUtf8String().contains("Schema.createUnion");
        assertThat(compilation)
                .generatedSourceFile("event.avsc.nullablemultibranch.infrastructure.avro.SuccessResultToGenericRecordConverter")
                .isNotNull();
        assertThat(compilation)
                .generatedSourceFile("event.avsc.nullablemultibranch.infrastructure.avro.FailureResultToGenericRecordConverter")
                .isNotNull();
    }
    @Test
    void arrayBranchUnionGeneratesSealedInterfaceWithStringAndListBranches() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/arraybranch/source/ArrayBranchAvsc.java"));
        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("event.avsc.arraybranch.ArrayBranchAvscEvent")
                .contentsAsUtf8String().contains("Tags tags");
        assertThat(compilation).generatedSourceFile("event.avsc.arraybranch.Tags")
                .contentsAsUtf8String().contains("sealed interface Tags");
        assertThat(compilation).generatedSourceFile("event.avsc.arraybranch.TagsString")
                .contentsAsUtf8String().contains("String value");
        assertThat(compilation).generatedSourceFile("event.avsc.arraybranch.TagsStringList")
                .contentsAsUtf8String().contains("List<String> value");
        assertThat(compilation)
                .generatedSourceFile("event.avsc.arraybranch.infrastructure.avro.TagsSchemaFactory")
                .contentsAsUtf8String().contains("Schema.createUnion");
    }@Test
    void avscArtifactsFromDependencyAreNotRegeneratedInConsumerModule() {
        var dependencyClasspath = compileDependencyClasspath(
                sourceOf("event/avsc/dependency/source/DependencyAvsc.java"));
        try {
            var compilation = javac()
                    .withOptions(classpathOptionsWith(dependencyClasspath))
                    .withProcessors(new PrefabProcessor())
                    .compile(sourceOf("event/avsc/dependencyconsumer/source/DependencyConsumer.java"));

            assertThat(compilation).succeeded();
            assertFalse(compilation.generatedSourceFiles().stream()
                    .anyMatch(file -> file.toUri().getPath().endsWith("/event/avsc/dependency/DependencyAvscEvent.java")));
            assertFalse(compilation.generatedSourceFiles().stream().anyMatch(file -> file.toUri().getPath().endsWith(
                    "/event/avsc/dependency/infrastructure/avro/DependencyAvscEventSchemaFactory.java")));
            assertFalse(compilation.generatedSourceFiles().stream().anyMatch(file -> file.toUri().getPath().endsWith(
                    "/event/avsc/dependency/infrastructure/avro/DependencyAvscEventToGenericRecordConverter.java")));
            assertFalse(compilation.generatedSourceFiles().stream().anyMatch(file -> file.toUri().getPath().endsWith(
                    "/event/avsc/dependency/infrastructure/avro/GenericRecordToDependencyAvscEventConverter.java")));
        } finally {
            deleteRecursively(dependencyClasspath);
        }
    }

    @Test
    void avscDependencyEventAssertionsAreNotRegeneratedInConsumerModule() {
        var dependencyClasspath = compileDependencyClasspath(
                sourceOf("event/avsc/dependency/source/DependencyAvsc.java"));
        try {
            var compilation = javac()
                    .withOptions(classpathOptionsWith(dependencyClasspath))
                    .withProcessors(new PrefabProcessor())
                    .compile(sourceOf("event/avsc/dependencygeneratedconsumer/source/DependencyGeneratedConsumer.java"));

            assertThat(compilation).succeeded();
            assertFalse(compilation.generatedSourceFiles().stream().anyMatch(file -> file.toUri().getPath().endsWith(
                    "/event/avsc/dependency/DependencyAvscEventAssert.java")));
            assertFalse(compilation.generatedSourceFiles().stream().anyMatch(file -> file.toUri().getPath().endsWith(
                    "/event/avsc/dependency/Assertions.java")));
        } finally {
            deleteRecursively(dependencyClasspath);
        }
    }

    @Test
    void lowercaseAvscTypeNamesAreCapitalisedInGeneratedJava() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/lowercase/source/LowercaseAvsc.java"));
        assertThat(compilation).succeeded();
        // Record name "lowercaseAvscEvent" must be capitalised to "LowercaseAvscEvent"
        assertThat(compilation).generatedSourceFile("event.avsc.lowercase.LowercaseAvscEvent")
                .contentsAsUtf8String()
                .contains("name = \"lowercaseAvscEvent\"");
        // Enum name "lowercaseCategory" must be capitalised to "LowercaseCategory"
        assertThat(compilation).generatedSourceFile("event.avsc.lowercase.LowercaseCategory")
                .contentsAsUtf8String()
                .contains("name = \"lowercaseCategory\"");
        // Enum values must be preserved
        assertThat(compilation).generatedSourceFile("event.avsc.lowercase.LowercaseCategory")
                .contentsAsUtf8String()
                .contains("ACTIVE");
        // Generated event implements the contract interface
        assertThat(compilation).generatedSourceFile("event.avsc.lowercase.LowercaseAvscEvent")
                .contentsAsUtf8String()
                .contains("implements LowercaseAvsc");
    }

    @Test
    void crossAvscBinaryIncompatibleNestedRecordFailsCompilation() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/crossincompatible/source/CrossIncompatibleAvsc.java"));
        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("event.avsc.crossincompatible.Address");
        assertThat(compilation).hadErrorContaining("CrossEventA.avsc");
        assertThat(compilation).hadErrorContaining("CrossEventB.avsc");
        assertThat(compilation).hadErrorContaining("not binary-compatible");
    }

    @Test
    void crossAvscBinaryCompatibleRecordWithDifferentDocEmitsWarning() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/crossdocwarning/source/CrossDocWarningAvsc.java"));
        assertThat(compilation).succeeded();
        assertThat(compilation).hadWarningContaining("event.avsc.crossdocwarning.Shared");
        assertThat(compilation).hadWarningContaining("code");
        assertThat(compilation).hadWarningContaining("CrossEventC.avsc");
        assertThat(compilation).hadWarningContaining("CrossEventD.avsc");
    }

    private static void deleteRecursively(Path root) {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(root)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void defaultsAvscEvent_builderFieldsAreInitialisedFromAvscDefaults() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/defaults/source/DefaultsAvsc.java"));
        assertThat(compilation).succeeded();
        var generated = assertThat(compilation).generatedSourceFile("event.avsc.defaults.DefaultsAvscEvent")
                .contentsAsUtf8String();

        // String default
        generated.contains("label = \"unknown\"");
        // int default
        generated.contains("count = 0");
        // long default
        generated.contains("total = 0L");
        // double default
        generated.contains("ratio = 0.0");
        // float default
        generated.contains("factor = (float) 1.0");
        // boolean default
        generated.contains("active = true");
        // array default (empty list)
        generated.contains("tags = java.util.List.of()");
        // null default on nullable field
        generated.contains("nickname = null");
        // enum default
        generated.contains("status = event.avsc.defaults.DefaultStatus.PENDING");
        // field with no default must not have an initialiser in the Builder
        generated.contains("String required");
    }

    @Test
    void generateAnnotationOnEventContractIsPropagatedToGeneratedRecord() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/generate/source/GenerateAnnotatedAvsc.java"));
        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("event.avsc.generate.GenerateAnnotatedAvscEvent")
                .contentsAsUtf8String()
                .contains("@Generate(");
        assertThat(compilation).generatedSourceFile("event.avsc.generate.GenerateAnnotatedAvscEvent")
                .contentsAsUtf8String()
                .contains("plugin = AvscPlugin.class");
        assertThat(compilation).generatedSourceFile("event.avsc.generate.GenerateAnnotatedAvscEvent")
                .contentsAsUtf8String()
                .contains("enabled = false");
    }

    @Test
    void avscConfiguredInterfacesAreImplementedByMatchingGeneratedRecordsAndEnums() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/interfaceimplementation/source/InterfaceImplementationAvsc.java"));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("event.avsc.interfaceimplementation.LifecycleStarted")
                .contentsAsUtf8String()
                .contains("implements InterfaceImplementationAvsc, LifecycleEvent, SharedLifecycleEvent");
        assertThat(compilation).generatedSourceFile("event.avsc.interfaceimplementation.LifecycleStopped")
                .contentsAsUtf8String()
                .contains("implements InterfaceImplementationAvsc, LifecycleEvent");
        assertThat(compilation).generatedSourceFile("event.avsc.interfaceimplementation.Status")
                .contentsAsUtf8String()
                .contains("enum Status implements LifecycleStatus");
    }

    // -------------------------------------------------------------------------
    // Schema-contract validation: compact-constructor checks (TASK-257)
    // -------------------------------------------------------------------------

    @Test
    void compactConstructorContainsRequireNonNullForNonNullableFields() {
        assertThat(nullableCompilation).succeeded();
        var source = assertThat(nullableCompilation)
                .generatedSourceFile("event.avsc.NullableAvscEvent")
                .contentsAsUtf8String();
        // Non-nullable string fields must have null guards
        source.contains("requireNonNull(id, \"id\")");
        source.contains("requireNonNull(name, \"name\")");
        // Nullable field must NOT have a null guard
        source.doesNotContain("requireNonNull(description");
    }

    @Test
    void compactConstructorOmitsRequireNonNullForPrimitiveFields() {
        assertThat(simpleCompilation).succeeded();
        var source = assertThat(simpleCompilation)
                .generatedSourceFile("event.avsc.SimpleAvscEvent")
                .contentsAsUtf8String();
        // String field must have a null guard
        source.contains("requireNonNull(name, \"name\")");
        // Primitive fields (int, double, boolean) must NOT have null guards
        source.doesNotContain("requireNonNull(age");
        source.doesNotContain("requireNonNull(score");
        source.doesNotContain("requireNonNull(active");
    }

    @Test
    void compactConstructorContainsListCopyOfForArrayField() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/array/source/ArrayAvsc.java"));
        assertThat(compilation).succeeded();
        var source = assertThat(compilation)
                .generatedSourceFile("event.avsc.ArrayAvscEvent")
                .contentsAsUtf8String();
        // Non-nullable list field must have a requireNonNull followed by List.copyOf
        source.contains("requireNonNull(tags, \"tags\")");
        source.contains("List.copyOf(tags)");
    }

    @Test
    void compactConstructorContainsRequireNonNullForReferenceTypedUnionBranchValue() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("event/avsc/scalarunion/source/ScalarUnionAvsc.java"));
        assertThat(compilation).succeeded();
        // String branch wrapper: reference type — must guard its value
        assertThat(compilation).generatedSourceFile("event.avsc.scalarunion.ExactValueString")
                .contentsAsUtf8String()
                .contains("requireNonNull(value, \"value\")");
        // Double branch wrapper: primitive type — must NOT guard its value
        assertThat(compilation).generatedSourceFile("event.avsc.scalarunion.ExactValueDouble")
                .contentsAsUtf8String()
                .doesNotContain("requireNonNull(value");
    }

    @Test
    void compactConstructorContainsGuardedListCopyOfForNullableArrayField() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf(
                        "event/avsc/nullablearraynestedsinglevaluedrecord/source/NullableArrayNestedSingleValuedRecordAvsc.java"));
        assertThat(compilation).succeeded();
        // Non-nullable array field on top-level record must use List.copyOf unconditionally
        assertThat(compilation)
                .generatedSourceFile("event.avsc.NullableArrayNestedSingleValuedRecordAvscEvent")
                .contentsAsUtf8String()
                .contains("List.copyOf(contactList)");
    }
}
