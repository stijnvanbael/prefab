package be.appify.prefab.avro.processor;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.api.PrefabInternal;
import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.format.EventFormats;
import be.appify.prefab.processor.format.SerializationFormatPlugin;
import be.appify.prefab.processor.format.StreamStateFormats;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.event.EventPlatformPluginSupport;
import be.appify.prefab.processor.event.EventBindings;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * A plugin for generating Avro converters and schema factories for events annotated with {@link Event} with Avro serialization.
 */
@PrefabInternal
public class AvroPlugin implements SerializationFormatPlugin {
    private EventToGenericRecordConverterWriter toGenericRecordConverterWriter;
    private GenericRecordToEventConverterWriter toEventConverterWriter;
    private EventSchemaFactoryWriter eventSchemaFactoryWriter;
    private ReaderSchemaRegistrarWriter readerSchemaRegistrarWriter;
    private final Set<String> writtenRegistrarNames = new LinkedHashSet<>();
    private PrefabContext context;
    private final Set<String> writtenTypeNames = new LinkedHashSet<>();
    private final Set<String> writtenToEventOnlyTypeNames = new LinkedHashSet<>();
    private final java.util.Map<String, TypeManifest> schemaOwners = new java.util.HashMap<>();

    @Override
    public Class<? extends SerializationFormat> formatType() {
        return AvroFormat.class;
    }

    @Override
    public ChronoUnit temporalPrecision() {
        return AvroFormat.TEMPORAL_PRECISION;
    }

    @Override
    public Optional<ConformanceFixture> conformanceFixture(TypeManifest payload) {
        var packageName = payload.packageName() + ".infrastructure.avro";
        var name = AvroSupport.generatedName(payload);
        var fixture = ClassName.get("be.appify.prefab.test.conformance", "AvroConformanceFixture");
        return Optional.of(new ConformanceFixture(CodeBlock.of("$T.create($T.class, $T.class, $T.class)",
                fixture,
                ClassName.get(packageName, name + "ToGenericRecordConverter"),
                ClassName.get(packageName, "GenericRecordTo" + name + "Converter"),
                ClassName.get(packageName, name + "ReaderSchemaRegistrar")), true));
    }

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
        toGenericRecordConverterWriter = new EventToGenericRecordConverterWriter(context);
        toEventConverterWriter = new GenericRecordToEventConverterWriter(context);
        eventSchemaFactoryWriter = new EventSchemaFactoryWriter(context);
        readerSchemaRegistrarWriter = new ReaderSchemaRegistrarWriter(context);
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> manifests) {
        var eventTypes = context.eventElements()
                .filter(e -> EventPlatformPluginSupport.isAvscGeneratedRecord(e)
                        || EventFormats.uses(e, AvroFormat.class, context))
                .flatMap(element -> EventBindings.typesOf(element, context))
                .filter(type -> EventPlatformPluginSupport.isAvscGeneratedRecord(type.asElement())
                        || EventFormats.formatOf(type, context).equals(AvroFormat.class.getName()));
        var stateTypes = context.streamStateElementsFromCurrentCompilation()
                .filter(element -> StreamStateFormats.uses(element, AvroFormat.class, context))
                .map(element -> TypeManifest.of(element.asType(), context.processingEnvironment()));
        var events = Stream.concat(eventTypes, stateTypes).distinct().toList();
        events.forEach(this::writeConvertersIfNotWritten);
        allNestedTypes(events).forEach(this::writeNestedTypeIfNotWritten);
        sealedSubtypes(events).forEach(this::writeConvertersIfNotWritten);
        Stream.concat(events.stream(), sealedSubtypes(events).stream()).forEach(this::writeReaderSchemaRegistrarIfNotWritten);
        var supertypes = avroEventSupertypes(events);
        supertypes.stream()
                .filter(AvroPlugin::isAvscContract)
                .forEach(this::writeConvertersIfNotWritten);
        supertypes.stream()
                .filter(type -> !isAvscContract(type))
                .forEach(this::writeToEventConverterIfNotWritten);
    }

    /**
     * Writes infrastructure for a nested type. Avro union sealed interfaces only get a schema
     * factory; serialisation/deserialisation is handled inline by the parent converter.
     */
    private void writeNestedTypeIfNotWritten(TypeManifest type) {
        if (isAvroUnion(type)) {
            var key = type.asTypeName().toString();
            if (!writtenTypeNames.contains(key)) {
                eventSchemaFactoryWriter.writeSchemaFactory(type);
                writtenTypeNames.add(key);
            }
        } else {
            writeConvertersIfNotWritten(type);
        }
    }

    private void writeConvertersIfNotWritten(TypeManifest type) {
        var key = type.asTypeName().toString();
        if (writtenTypeNames.contains(key)) {
            return;
        }
        var schemaName = eventSchemaFactoryWriter.avroNamespaceOf(type) + "." + EventSchemaFactoryWriter.avroSchemaNameOf(type);
        var owner = schemaOwners.putIfAbsent(schemaName, type);
        if (owner != null && !owner.equals(type)) {
            context.logError("Avro schema name collision between " + owner + " and " + type, type.asElement());
            return;
        }
        var wroteAll = toGenericRecordConverterWriter.writeConverter(type)
                && toEventConverterWriter.writeConverter(type)
                && eventSchemaFactoryWriter.writeSchemaFactory(type);
        if (wroteAll) {
            writtenTypeNames.add(key);
        }
    }

    /** Only concrete records are read with a reader schema; sealed interfaces and contracts have union schemas. */
    private void writeReaderSchemaRegistrarIfNotWritten(TypeManifest type) {
        var key = type.asTypeName().toString();
        var concrete = type.asElement() != null && type.asElement().getKind().isClass() && !type.isSealed();
        if (concrete && writtenTypeNames.contains(key) && writtenRegistrarNames.add(key)) {
            readerSchemaRegistrarWriter.writeRegistrar(type);
        }
    }

    private void writeToEventConverterIfNotWritten(TypeManifest type) {
        var key = type.asTypeName().toString();
        if (writtenTypeNames.contains(key) || writtenToEventOnlyTypeNames.contains(key)) {
            return;
        }
        if (toEventConverterWriter.writeConverter(type)) {
            writtenToEventOnlyTypeNames.add(key);
        }
    }

    private static List<TypeManifest> avroEventSupertypes(List<TypeManifest> events) {
        return events.stream()
                .map(event -> event.supertypeWithAnnotation(Event.class))
                .flatMap(Optional::stream)
                .distinct()
                .toList();
    }

    private static boolean isAvscContract(TypeManifest type) {
        return type.asElement() != null && type.asElement().getAnnotation(Avsc.class) != null;
    }

    /**
     * Returns {@code true} when {@code type} is a sealed interface generated by
     * {@link AvscEventWriter} to represent an Avro multi-branch union field.
     * <p>
     * The heuristic: a sealed interface with no {@link Event} annotation whose every permitted
     * subtype is a single-value wrapper record.
     * </p>
     */
    public static boolean isAvroUnion(TypeManifest type) {
        if (!type.isSealed()) return false;
        if (type.asElement() != null && type.asElement().getAnnotationsByType(Event.class).length > 0) return false;
        var subtypes = type.permittedSubtypes();
        return !subtypes.isEmpty() && subtypes.stream().allMatch(TypeManifest::isSingleValueType);
    }

    /**
     * Returns the nested-record component types from the permitted subtypes of an Avro union
     * sealed interface. These are the types that require their own converters injected into the
     * parent record's converters.
     */
    public static List<TypeManifest> avroUnionRecordBranches(TypeManifest unionType) {
        return unionType.permittedSubtypes().stream()
                .filter(TypeManifest::isSingleValueType)
                .map(st -> st.fields().getFirst().type())
                .filter(AvroPlugin::isNestedRecord)
                .toList();
    }

    static List<TypeManifest> nestedTypes(List<TypeManifest> events) {
        return Stream.concat(events.stream(), sealedSubtypes(events).stream())
                .flatMap(event -> event.fields().stream())
                .map(VariableManifest::type)
                .filter(type -> isNestedRecord(type) || isListOfNestedRecord(type))
                .map(type -> isListOfNestedRecord(type) ? type.parameters().getFirst() : type)
                .distinct()
                .toList();
    }

    /**
     * Returns all nested types reachable from {@code events}, traversing transitively.
     * <p>
     * For sealed Avro union interfaces (detected by {@link #isAvroUnion}), branch record types are
     * collected via {@link #avroUnionRecordBranches} so their converters and schema factories can be
     * generated. Non-union sealed types use {@link #nestedTypes} as usual.
     * </p>
     */
    static List<TypeManifest> allNestedTypes(List<TypeManifest> events) {
        var toProcess = new ArrayDeque<>(nestedTypes(events));
        // LinkedHashSet preserves insertion order and provides O(1) contains() checks,
        // replacing the previous ArrayList that caused O(n^2) deduplication behaviour.
        var result = new LinkedHashSet<>(toProcess);
        while (!toProcess.isEmpty()) {
            var type = toProcess.poll();
            var children = isAvroUnion(type) ? avroUnionRecordBranches(type) : nestedTypes(List.of(type));
            children.stream()
                    .filter(t -> !result.contains(t))
                    .forEach(t -> {
                        result.add(t);
                        toProcess.add(t);
                    });
        }
        return List.copyOf(result);
    }

    static List<TypeManifest> sealedSubtypes(List<TypeManifest> events) {
        return events.stream()
                .flatMap(event -> event.permittedSubtypes().stream())
                .distinct()
                .toList();
    }

    private static boolean isListOfNestedRecord(TypeManifest type) {
        return type.is(List.class) && isNestedRecord(type.parameters().getFirst());
    }

    static boolean isNestedRecord(TypeManifest type) {
        return !type.isStandardType() && !type.isEnum() && !isLogicalType(type) && !type.isCustomType();
    }

    static boolean isLogicalType(TypeManifest type) {
        return type.is(Instant.class)
                || type.is(LocalDate.class)
                || type.is(Duration.class)
                || type.is(BigDecimal.class)
                || type.is(BigInteger.class)
                || type.is(UUID.class)
                || (type.isSingleValueType() && type.fields().getFirst().type().isStandardType());
    }
}
