package be.appify.prefab.avro.processor;

import be.appify.prefab.avro.SchemaSupport;
import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.AvscFiles;
import be.appify.prefab.core.annotations.Decimal;
import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.core.annotations.Doc;
import be.appify.prefab.core.annotations.Example;
import be.appify.prefab.core.annotations.AvroSchema;
import be.appify.prefab.processor.AnnotationManifest;
import be.appify.prefab.processor.OutputTargetFileOutput;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.CompilerResources;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.error.PrefabProcessingException;
import be.appify.prefab.processor.event.EventBindings;
import com.palantir.javapoet.*;
import org.jspecify.annotations.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Stream;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import org.apache.avro.LogicalTypes;
import org.apache.avro.Schema;

import static be.appify.prefab.avro.processor.AvroPlugin.avroUnionRecordBranches;
import static be.appify.prefab.avro.processor.AvroPlugin.isAvroUnion;
import static be.appify.prefab.avro.processor.AvroPlugin.isNestedRecord;
import static be.appify.prefab.avro.processor.AvroPlugin.nestedTypes;
import static be.appify.prefab.avro.processor.AvroPlugin.sealedSubtypes;
import static be.appify.prefab.avro.processor.AvroSupport.componentAnnotation;
import static be.appify.prefab.processor.event.EventEvolutionSupport.defaultValueOf;
import static be.appify.prefab.processor.event.EventEvolutionSupport.previousNamesOf;
import static org.apache.commons.lang3.StringUtils.capitalize;
import static org.apache.commons.lang3.StringUtils.uncapitalize;

class EventSchemaFactoryWriter {

    private static final String AVRO_PACKAGE_SUFFIX = "infrastructure.avro";
    private static final int DEFAULT_DECIMAL_PRECISION = 19;
    private static final int DEFAULT_DECIMAL_SCALE = 4;
    private static final int DEFAULT_BIG_INTEGER_PRECISION = 38;

    private final PrefabContext context;

    /** Round-scoped cache: AVSC resource path → parsed Schema (avoids re-parsing the same file multiple times). */
    private final Map<String, Optional<Schema>> avscSchemaCache = new HashMap<>();

    /**
     * Round-scoped index: AVSC resource path → set of all simple record/enum names found in that file.
     * Built once on the first call and reused for every subsequent lookup within the same round.
     */
    private Map<String, Set<String>> avscRecordNamesIndex;

    EventSchemaFactoryWriter(PrefabContext context) {
        this.context = context;
    }

    boolean writeSchemaFactory(TypeManifest event) {
        if (isAvscContractInterface(event)) {
            return writeAvscInterfaceSchemaFactory(event);
        }

        var avscPath = findAvscPath(event).or(() -> findAvscPathFromEnclosingTypes(event));
        var preserveSingleValueRecords = avscPath.isPresent();
        var avscSchema = avscPath.flatMap(this::cachedAvscSchema)
                .map(schema -> schemaForCurrentType(schema, event));

        var directAvscPath = findDirectAvscPath(event);

        var name = schemaFactorySimpleName(event);
        var type = TypeSpec.classBuilder(name)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(componentAnnotation(event, name))
                .addField(FieldSpec.builder(Schema.class, "schema", Modifier.PRIVATE, Modifier.FINAL).build())
                .addMethod(constructor(event, preserveSingleValueRecords, directAvscPath.orElse(null), avscSchema.orElse(null)))
                .addMethod(createSchemaMethod());
        directAvscPath.ifPresent(path -> type.addMethods(runtimeAvscValidationMethods(event, path)));

        var fileWriter = newFileWriter();
        fileWriter.setOriginatingElements(event.asElement());
        fileWriter.writeFile(event.packageName(), name, type.build());
        return true;
    }

    private Optional<String> findAvscPath(TypeManifest event) {
        var directMatch = findDirectAvscPath(event);
        if (directMatch.isPresent()) {
            return directMatch;
        }

        var recordSimpleName = event.simpleName();
        var index = avscRecordNamesIndex();
        var directOrNestedMatch = index.entrySet().stream()
                .filter(entry -> avroTypeNames(recordSimpleName).anyMatch(entry.getValue()::contains))
                .map(Map.Entry::getKey)
                .findFirst();
        if (directOrNestedMatch.isPresent()) {
            return directOrNestedMatch;
        }
        return index.size() == 1 && belongsToAvscContract(event)
                ? Optional.of(index.keySet().iterator().next())
                : Optional.empty();
    }

    private boolean belongsToAvscContract(TypeManifest event) {
        if (!(event.asElement() instanceof TypeElement eventType)) {
            return false;
        }

        var type = eventType;
        while (true) {
            if (type.getAnnotation(Avsc.class) != null
                    || avscPathsFromImplementedInterfaces(type).findAny().isPresent()) {
                return true;
            }
            if (!(type.getEnclosingElement() instanceof TypeElement enclosingType)) {
                return false;
            }
            type = enclosingType;
        }
    }

    /**
     * Returns the AVSC path only when this type is a <em>direct</em> participant of an {@code @Avsc}-annotated
     * interface (i.e. it implements such an interface and its name appears as a top-level named type in that file).
     * Nested/embedded types that happen to be referenced inside the same AVSC are intentionally excluded so that
     * compatibility validation is not duplicated: validating the top-level record implicitly covers all nested ones.
     */
    private Optional<String> findDirectAvscPath(TypeManifest event) {
        if (!(event.asElement() instanceof TypeElement typeElement)) {
            return Optional.empty();
        }
        var recordSimpleName = event.simpleName();
        return avscPathsFromImplementedInterfaces(typeElement)
                .filter(path -> matchesRecordName(path, recordSimpleName))
                .findFirst();
    }

    private Optional<String> findAvscPathFromEnclosingTypes(TypeManifest event) {
        if (!(event.asElement() instanceof TypeElement typeElement)) {
            return Optional.empty();
        }
        var enclosing = typeElement.getEnclosingElement();
        while (enclosing instanceof TypeElement enclosingType) {
            var path = findAvscPath(TypeManifest.of(enclosingType.asType(), context.processingEnvironment()));
            if (path.isPresent()) {
                return path;
            }
            enclosing = enclosingType.getEnclosingElement();
        }
        return Optional.empty();
    }

    /**
     * Returns the round-scoped path-to-record-names index, building it on the first call.
     * Each AVSC path found across all {@code @Avsc}-annotated interfaces is parsed once and its
     * top-level and nested named types are indexed for O(1) lookup.
     */
    private Map<String, Set<String>> avscRecordNamesIndex() {
        if (avscRecordNamesIndex == null) {
            avscRecordNamesIndex = new HashMap<>();
            avscAnnotatedInterfaces()
                    .flatMap(e -> AvscFiles.resolve(Objects.requireNonNull(e.getAnnotation(Avsc.class)))
                            .definitions()
                            .stream()
                            .map(AvscFiles.Definition::path))
                    .distinct()
                    .forEach(path -> avscRecordNamesIndex.put(path, collectNamedTypes(path)));
        }
        return avscRecordNamesIndex;
    }

    /** Collects all simple names of named types (records and enums) found in the AVSC at {@code path}. */
    private Set<String> collectNamedTypes(String path) {
        return cachedAvscSchema(path)
                .map(schema -> {
                    Set<String> names = new HashSet<>();
                    collectNamedTypes(schema, names, new HashSet<>());
                    return names;
                })
                .orElse(Set.of());
    }

    private void collectNamedTypes(Schema schema, Set<String> names, Set<String> visited) {
        if (schema == null) {
            return;
        }
        switch (schema.getType()) {
            case RECORD -> {
                var fullName = schema.getFullName();
                if (fullName != null && !visited.add(fullName)) {
                    return;
                }
                names.add(schema.getName());
                schema.getFields().forEach(field -> collectNamedTypes(field.schema(), names, visited));
            }
            case ENUM -> names.add(schema.getName());
            case ARRAY -> collectNamedTypes(schema.getElementType(), names, visited);
            case UNION -> schema.getTypes().forEach(type -> collectNamedTypes(type, names, visited));
            default -> { /* primitives and other types have no named type to index */ }
        }
    }

    /** Returns the cached parsed schema for the given AVSC path, parsing it from disk/classpath if not yet loaded. */
    private Optional<Schema> cachedAvscSchema(String avscPath) {
        return avscSchemaCache.computeIfAbsent(avscPath, path -> {
            try (var stream = openResource(path)) {
                if (stream == null) {
                    return Optional.empty();
                }
                return Optional.of(new Schema.Parser().parse(stream));
            } catch (IOException | RuntimeException e) {
                throw new PrefabProcessingException(null, "Avro",
                        "AVSC file '%s' cannot be read or parsed: %s".formatted(path, e.getMessage()),
                        "fix the schema so that it is valid Avro JSON",
                        e);
            }
        });
    }

    String avroNamespaceOf(TypeManifest type) {
        // @AvroSchema.namespace() takes precedence, then the AVSC file namespace, then the Java package name.
        return type.annotationsOfType(AvroSchema.class).stream()
                .map(AvroSchema::namespace)
                .filter(ns -> !ns.isBlank())
                .findFirst()
                .or(() -> findAvscPath(type)
                        .flatMap(this::cachedAvscSchema)
                        .map(Schema::getNamespace)
                        .filter(ns -> !ns.isBlank()))
                .orElse(type.packageName());
    }

    /**
     * Returns the Avro schema name for the type, honouring any {@link AvroSchema#name()} override.
     * Falls back to the Java simple class name when no override is present.
     */
    static String avroSchemaNameOf(TypeManifest type) {
        return type.annotationsOfType(AvroSchema.class).stream()
                .map(AvroSchema::name)
                .filter(name -> !name.isBlank())
                .findFirst()
                .orElse(type.simpleName().replace('.', '_')) + EventBindings.suffix(type);
    }

    private java.util.stream.Stream<TypeElement> avscAnnotatedInterfaces() {
        return context.roundEnvironment().getElementsAnnotatedWith(Avsc.class).stream()
                .filter(element -> element.getKind().isInterface())
                .map(TypeElement.class::cast)
                .filter(type -> type.getAnnotation(Avsc.class) != null);
    }

    private java.util.stream.Stream<String> avscPathsFromImplementedInterfaces(TypeElement typeElement) {
        return typeElement.getInterfaces().stream()
                .map(iface -> (TypeElement) ((DeclaredType) iface).asElement())
                .filter(iface -> iface.getAnnotation(Avsc.class) != null)
                .flatMap(iface -> AvscFiles.resolve(Objects.requireNonNull(iface.getAnnotation(Avsc.class)))
                        .definitions()
                        .stream()
                        .map(AvscFiles.Definition::path));
    }

    private boolean matchesRecordName(String avscPath, String recordSimpleName) {
        return cachedAvscSchema(avscPath)
                .map(parsedSchema -> avroTypeNames(recordSimpleName)
                        .anyMatch(typeName -> containsNamedType(parsedSchema, typeName)))
                .orElse(false);
    }

    private Stream<String> avroTypeNames(String javaSimpleName) {
        var avroSimpleName = toAvroSimpleName(javaSimpleName);
        if (javaSimpleName.equals(avroSimpleName)) {
            return Stream.of(javaSimpleName);
        }
        return Stream.of(javaSimpleName, avroSimpleName);
    }

    private String toAvroSimpleName(String javaSimpleName) {
        var lastDotIndex = javaSimpleName.lastIndexOf('.');
        return lastDotIndex >= 0 ? javaSimpleName.substring(lastDotIndex + 1) : javaSimpleName;
    }

    private boolean containsNamedType(Schema schema, String simpleName) {
        return containsNamedType(schema, simpleName, new HashSet<>());
    }

    private boolean containsNamedType(Schema schema, String simpleName, Set<String> visited) {
        if (schema == null) {
            return false;
        }

        switch (schema.getType()) {
            case RECORD -> {
                var fullName = schema.getFullName();
                if (fullName != null && !visited.add(fullName)) {
                    return false;
                }
                if (schema.getName().equals(simpleName)) {
                    return true;
                }
                return schema.getFields().stream().anyMatch(field -> containsNamedType(field.schema(), simpleName, visited));
            }
            case ENUM -> {
                return schema.getName().equals(simpleName);
            }
            case ARRAY -> {
                return containsNamedType(schema.getElementType(), simpleName, visited);
            }
            case UNION -> {
                return schema.getTypes().stream().anyMatch(type -> containsNamedType(type, simpleName, visited));
            }
            default -> {
                return false;
            }
        }
    }

    private InputStream openResource(String path) throws IOException {
        return CompilerResources.open(context.processingEnvironment().getFiler(), path, getClass().getClassLoader()).orElse(null);
    }

    /**
     * Generates a schema factory for an {@code @Avsc}-annotated contract interface.
     * <p>
     * When there is a single concrete record the factory simply delegates to that record's schema
     * factory. When multiple records exist the factory builds an Avro union schema.
     */
    private boolean writeAvscInterfaceSchemaFactory(TypeManifest contractInterface) {
        var implementations = resolveImplementations(contractInterface);

        // Skip round 1: concrete records are compiled in round 2 and not yet available.
        if (implementations.isEmpty()) {
            return false;
        }

        var name = schemaFactorySimpleName(contractInterface);
        var constructor = buildImplementationConstructor(implementations);
        var type = TypeSpec.classBuilder(name)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(componentAnnotation(contractInterface, name))
                .addField(FieldSpec.builder(Schema.class, "schema", Modifier.PRIVATE, Modifier.FINAL).build())
                .addMethod(constructor)
                .addMethod(createSchemaMethod());
        implementations.forEach(impl -> type.addField(FieldSpec.builder(
                        schemaFactoryClassName(impl),
                        schemaFactoryFieldName(impl),
                        Modifier.PRIVATE,
                        Modifier.FINAL)
                .build()));

        var fileWriter = newFileWriter();
        fileWriter.setOriginatingElements(Stream.concat(
                Stream.of(contractInterface.asElement()),
                implementations.stream().map(TypeManifest::asElement))
                .toArray(TypeElement[]::new));
        fileWriter.writeFile(contractInterface.packageName(), name, type.build());
        return true;
    }

    private List<TypeManifest> resolveImplementations(TypeManifest contractInterface) {
        return context.eventElementsFromCurrentCompilation()
                .filter(e -> !e.equals(contractInterface.asElement()))
                .filter(e -> context.processingEnvironment().getTypeUtils()
                        .isSubtype(e.asType(), contractInterface.asElement().asType()))
                .map(e -> TypeManifest.of(e.asType(), context.processingEnvironment()))
                .toList();
    }


    private MethodSpec buildImplementationConstructor(List<TypeManifest> implementations) {
        var constructor = MethodSpec.constructorBuilder().addModifiers(Modifier.PUBLIC);
        implementations.forEach(impl -> addSchemaFactoryField(impl, constructor));
        constructor.addStatement(buildSchemaInitializer(implementations));
        return constructor.build();
    }

    private void addSchemaFactoryField(TypeManifest impl, MethodSpec.Builder constructor) {
        var fieldName = schemaFactoryFieldName(impl);
        var fieldType = schemaFactoryClassName(impl);
        constructor.addParameter(fieldType, fieldName)
                .addStatement("this.$L = $L", fieldName, fieldName);
    }

    private CodeBlock buildSchemaInitializer(List<TypeManifest> implementations) {
        if (implementations.size() == 1) {
            return CodeBlock.of("this.schema = $L.createSchema()", schemaFactoryFieldName(implementations.getFirst()));
        }
        return CodeBlock.of("this.schema = $T.createUnion($T.of(\n    $L\n))",
                Schema.class, List.class,
                implementations.stream()
                        .map(impl -> CodeBlock.of("$L.createSchema()", schemaFactoryFieldName(impl)))
                        .collect(CodeBlock.joining(",\n    ")));
    }

    private MethodSpec constructor(
            TypeManifest event,
            boolean preserveSingleValueRecords,
            @Nullable String avscPath,
            @Nullable Schema avscSchema
    ) {
        var constructor = MethodSpec.constructorBuilder().addModifiers(Modifier.PUBLIC);
        if (avscPath != null) {
            // Schema is owned by the AVSC file — load it directly at runtime.
            // No nested factory parameters are needed because the schema is not built programmatically.
            constructor.addStatement("this.schema = loadExpectedSchema()");
        } else {
            if (isAvroUnion(event)) {
                // Avro union sealed interfaces: inject schema factories for record branch components only.
                // nestedTypes is intentionally skipped here: it would traverse sealedSubtypes and collect
                // the same branch record types that avroUnionRecordBranches already returns, causing duplicates.
                avroUnionRecordBranches(event).forEach(componentType -> addSchemaFactory(componentType, constructor));
            } else {
                nestedTypes(List.of(event)).forEach(nestedType -> addSchemaFactory(nestedType, constructor));
                sealedSubtypes(List.of(event)).forEach(subtype -> addSchemaFactory(subtype, constructor));
            }
            constructor.addStatement("this.schema = $L", createSchema(event, preserveSingleValueRecords, avscSchema));
        }
        return constructor.build();
    }

    private List<MethodSpec> runtimeAvscValidationMethods(TypeManifest event, String avscPath) {
        return List.of(runtimeExpectedSchemaLoaderMethod(event, avscPath));
    }

    private MethodSpec runtimeExpectedSchemaLoaderMethod(TypeManifest event, String avscPath) {
        var expectedSchemaName = toAvroSimpleName(event.simpleName());
        return MethodSpec.methodBuilder("loadExpectedSchema")
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC)
                .returns(Schema.class)
                .beginControlFlow("try (var stream = $T.class.getClassLoader().getResourceAsStream($S))",
                        schemaFactoryClassName(event),
                        avscPath)
                .beginControlFlow("if (stream == null)")
                .addStatement("throw new $T(\"AVSC file not found on classpath: $L\")",
                        IllegalStateException.class,
                        avscPath)
                .endControlFlow()
                .addStatement("var parsedSchema = new $T().parse(stream)", Schema.Parser.class)
                .addStatement("return $T.namedTypeOf(parsedSchema, $S)", SchemaSupport.class, expectedSchemaName)
                .nextControlFlow("catch ($T e)", IOException.class)
                .addStatement("throw new $T(\"Could not read AVSC '$L' for '$L': \" + e.getMessage(), e)",
                        IllegalStateException.class,
                        avscPath,
                        event.simpleName())
                .nextControlFlow("catch ($T e)", RuntimeException.class)
                .addStatement("throw new $T(\"Could not validate AVSC '$L' for '$L': \" + e.getMessage(), e)",
                        IllegalStateException.class,
                        avscPath,
                        event.simpleName())
                .endControlFlow()
                .build();
    }

    private static void addSchemaFactory(TypeManifest nestedType, MethodSpec.Builder constructor) {
        constructor.addParameter(schemaFactoryClassName(nestedType), schemaFactoryFieldName(nestedType));
    }

    private static MethodSpec createSchemaMethod() {
        return MethodSpec.methodBuilder("createSchema")
                .addModifiers(Modifier.PUBLIC)
                .returns(Schema.class)
                .addStatement("return this.schema")
                .build();
    }

    private CodeBlock createSchema(TypeManifest type, boolean preserveSingleValueRecords, @Nullable Schema avscSchema) {
        return createSchema(type, preserveSingleValueRecords, avscSchema, null);
    }

    private CodeBlock createSchema(TypeManifest type, boolean preserveSingleValueRecords, @Nullable Schema avscSchema, @Nullable Decimal decimalAnnotation) {
        return switch (type) {
            case TypeManifest t when isLogicalType(t) -> createLogicalSchema(type, avscSchema, decimalAnnotation);
            case TypeManifest t when t.isStandardType() -> createPrimitiveSchema(type);
            case TypeManifest t when t.isEnum() -> createEnumSchema(type);
            case TypeManifest t when t.isCustomType() -> createCustomTypeSchema(type);
            default -> createRecordSchema(type, preserveSingleValueRecords, avscSchema);
        };
    }

    private static boolean isLogicalType(TypeManifest type) {
        return type.is(Instant.class)
                || type.is(LocalDate.class)
                || type.is(Duration.class)
                || type.is(BigDecimal.class)
                || type.is(BigInteger.class)
                || type.is(UUID.class);
    }


    private CodeBlock createCustomTypeSchema(TypeManifest type) {
        return AvroCustomTypes.schema(context, type)
                .orElseGet(() -> {
                    context.logError(
                            ("@CustomType '%s' has no Avro schema: no serialization-format plugin provides a " +
                            "custom-type mapping. Implement SerializationFormatPlugin.customType() to support " +
                            "Avro serialization for this type.").formatted(type),
                            type.asElement());
                    return CodeBlock.of("$T.create($T.NULL)", Schema.class, Schema.Type.class);
                });
    }

    private static CodeBlock createLogicalSchema(TypeManifest type, @Nullable Schema avscSchema, @Nullable Decimal decimalAnnotation) {
        if (type.is(Instant.class)) {
            return CodeBlock.of("$T.createLogicalSchema($T.LONG, $T.timestampMillis())",
                    SchemaSupport.class, Schema.Type.class, LogicalTypes.class);
        } else if (type.is(LocalDate.class)) {
            return CodeBlock.of("$T.createLogicalSchema($T.INT, $T.date())",
                    SchemaSupport.class, Schema.Type.class, LogicalTypes.class);
        } else if (type.is(Duration.class)) {
            return CodeBlock.of("$T.createLogicalSchema($T.LONG, $T.DURATION_MILLIS)",
                    SchemaSupport.class, Schema.Type.class, SchemaSupport.class);
        } else if (type.is(UUID.class)) {
            return CodeBlock.of("$T.createLogicalSchema($T.STRING, $T.uuid())",
                    SchemaSupport.class, Schema.Type.class, LogicalTypes.class);
        } else if (type.is(BigInteger.class)) {
            var precision = decimalAnnotation != null ? decimalAnnotation.precision() : DEFAULT_BIG_INTEGER_PRECISION;
            return CodeBlock.of("$T.createLogicalSchema($T.BYTES, $T.decimal($L, 0))",
                    SchemaSupport.class, Schema.Type.class, LogicalTypes.class, precision);
        } else if (type.is(BigDecimal.class)) {
            int precision;
            int scale;
            if (decimalAnnotation != null) {
                precision = decimalAnnotation.precision();
                scale = decimalAnnotation.scale();
            } else {
                var decimalSchema = decimalSchemaOf(avscSchema);
                precision = decimalSchema.map(EventSchemaFactoryWriter::decimalPrecision).orElse(DEFAULT_DECIMAL_PRECISION);
                scale = decimalSchema.map(EventSchemaFactoryWriter::decimalScale).orElse(DEFAULT_DECIMAL_SCALE);
            }
            return CodeBlock.of("$T.createLogicalSchema($T.BYTES, $T.decimal($L, $L))",
                    SchemaSupport.class,
                    Schema.Type.class,
                    LogicalTypes.class,
                    precision,
                    scale);
        }
        throw new PrefabProcessingException(type.asElement(), "Avro",
                    "event field type '%s' cannot be mapped to Avro.".formatted(type),
                    "use a supported type (primitives, String, UUID, Instant, LocalDate, Duration, BigDecimal, BigInteger,"
                            + " enums, records, List or single-value wrapper types) or provide an @Avsc schema",
                    null);
    }

    private static Optional<Schema> decimalSchemaOf(@Nullable Schema schema) {
        if (schema == null) {
            return Optional.empty();
        }
        if (isDecimalSchema(schema)) {
            return Optional.of(schema);
        }
        if (schema.getType() == Schema.Type.UNION) {
            return schema.getTypes().stream()
                    .filter(EventSchemaFactoryWriter::isDecimalSchema)
                    .findFirst();
        }
        return Optional.empty();
    }

    private static Schema schemaForCurrentType(Schema avscSchema, TypeManifest type) {
        var typeName = avroSchemaNameOf(type);
        if (typeName.equals(avscSchema.getName())) {
            return avscSchema;
        }
        if (avscSchema.getType() == Schema.Type.RECORD) {
            var field = avscSchema.getField(uncapitalize(typeName));
            if (field != null) {
                return field.schema();
            }
        }
        return avscSchema;
    }

    private static boolean isDecimalSchema(Schema schema) {
        var logicalType = schema.getLogicalType();
        return logicalType instanceof LogicalTypes.Decimal;
    }

    private static int decimalPrecision(Schema schema) {
        return ((LogicalTypes.Decimal) schema.getLogicalType()).getPrecision();
    }

    private static int decimalScale(Schema schema) {
        return ((LogicalTypes.Decimal) schema.getLogicalType()).getScale();
    }

    private CodeBlock createEnumSchema(TypeManifest type) {
        var enumValues = type.enumValues();
        if (enumValues.isEmpty()) {
            context.logError("Enum '%s' has no values and cannot generate an Avro enum schema."
                            .formatted(type.simpleName()),
                    type.asElement());
            return CodeBlock.of("$T.create($T.NULL)", Schema.class, Schema.Type.class);
        }

        return CodeBlock.of("$T.createEnum($S, $S, $S, $T.of($L), $S)",
                Schema.class,
                avroSchemaNameOf(type),
                type.doc().orElse(null),
                avroNamespaceOf(type),
                List.class,
                enumValues.stream()
                        .map(value -> CodeBlock.of("$S", value))
                        .collect(CodeBlock.joining(", ")),
                enumValues.getFirst());
    }

    private CodeBlock createPrimitiveSchema(TypeManifest type) {
        var schemaType = primitiveSchemaType(type);
        return CodeBlock.of("$T.create($T.$L)", Schema.class, Schema.Type.class, schemaType);
    }

    private Schema.Type primitiveSchemaType(TypeManifest type) {
        var primitiveType = type.asClass();
        if (primitiveType == String.class) return Schema.Type.STRING;
        if (primitiveType == int.class || primitiveType == Integer.class) return Schema.Type.INT;
        if (primitiveType == long.class || primitiveType == Long.class) return Schema.Type.LONG;
        if (primitiveType == double.class || primitiveType == Double.class) return Schema.Type.DOUBLE;
        if (primitiveType == float.class || primitiveType == Float.class) return Schema.Type.FLOAT;
        if (primitiveType == boolean.class || primitiveType == Boolean.class) return Schema.Type.BOOLEAN;

        context.logError("Unsupported standard type: %s".formatted(type.asClass().getName()), type.asElement());
        return Schema.Type.NULL;
    }

    private CodeBlock createRecordSchema(TypeManifest type, boolean preserveSingleValueRecords, @Nullable Schema avscSchema) {
        if (type.isSealed()) {
            return isAvroUnion(type) ? createAvroUnionSchema(type, avscSchema) : createSealedUnionSchema(type, avscSchema);
        }
        return createFlatRecordSchema(type, preserveSingleValueRecords, avscSchema);
    }

    /** Generates a union schema for a sealed event hierarchy (each subtype has its own schema factory). */
    private CodeBlock createSealedUnionSchema(TypeManifest type, @Nullable Schema avscSchema) {
        return CodeBlock.of("""
                        $T.createUnion($T.of(
                            $L
                        ))""",
                Schema.class,
                List.class,
                type.permittedSubtypes().stream()
                        .map(subtype -> CodeBlock.of("$L.createSchema()", schemaFactoryFieldName(subtype)))
                        .collect(CodeBlock.joining(",\n    ")));
    }

    /**
     * Generates a union schema for an Avro union sealed interface.
     * Each permitted subtype is a single-value wrapper; its component type determines the branch schema.
     */
    private CodeBlock createAvroUnionSchema(TypeManifest type, @Nullable Schema avscSchema) {
        return CodeBlock.of("$T.createUnion($T.of(\n    $L\n))",
                Schema.class,
                List.class,
                type.permittedSubtypes().stream()
                        .map(subtype -> avroUnionBranchSchema(subtype, avscSchema))
                        .collect(CodeBlock.joining(",\n    ")));
    }

    private CodeBlock avroUnionBranchSchema(TypeManifest branchType, @Nullable Schema avscSchema) {
        var componentType = branchType.fields().getFirst().type();
        if (isNestedRecord(componentType)) {
            return CodeBlock.of("$L.createSchema()", schemaFactoryFieldName(componentType));
        }
        if (componentType.is(java.util.List.class)) {
            // Array branch: generate an Avro array schema from the list element type.
            return CodeBlock.of("$T.createArray($L)", Schema.class,
                    createSchema(componentType.parameters().getFirst(), false, avscSchema));
        }
        return createSchema(componentType, false, avscSchema);
    }

    private CodeBlock createFlatRecordSchema(TypeManifest type, boolean preserveSingleValueRecords, @Nullable Schema avscSchema) {
        return withAliases(createRecordBlock(type, preserveSingleValueRecords, avscSchema), previousNamesOf(type));
    }

    private CodeBlock createRecordBlock(TypeManifest type, boolean preserveSingleValueRecords, @Nullable Schema avscSchema) {
        return CodeBlock.of("""
                        $T.createRecord($S, $S, $S, false, $T.of(
                                $L
                            ))""",
                Schema.class,
                avroSchemaNameOf(type),
                type.doc().orElse(null),
                avroNamespaceOf(type),
                List.class,
                type.fields().stream()
                        .filter(this::hasAvroSchema)
                        .map(field -> createField(field, preserveSingleValueRecords, fieldSchemaOf(avscSchema, field.name())))
                        .collect(CodeBlock.joining(",\n        ")));
    }

    private boolean hasAvroSchema(VariableManifest field) {
        if (!field.type().isCustomType()) {
            return true;
        }
        boolean supported = AvroCustomTypes.schema(context, field.type()).isPresent();
        if (!supported) {
            context.processingEnvironment().getMessager().printMessage(
                    javax.tools.Diagnostic.Kind.WARNING,
                    ("Field '%s' of @CustomType '%s' is omitted from the Avro schema: no " +
                    "serialization-format plugin provides a custom-type mapping. Implement " +
                    "SerializationFormatPlugin.customType() to include this field in the Avro schema.")
                            .formatted(field.name(), field.type()),
                    field.element());
        }
        return supported;
    }

    private CodeBlock createField(VariableManifest field, boolean preserveSingleValueRecords, @Nullable Schema avscSchema) {
        var schema = maybeArray(field, preserveSingleValueRecords, avscSchema);
        var doc = field.getAnnotation(Doc.class).map(d -> d.value().value()).orElse(null);
        var fieldBlock = buildFieldBlock(field, schema, doc);
        return wrapWithSampleIfPresent(field, wrapWithAliasesIfPresent(field, fieldBlock));
    }

    private CodeBlock buildFieldBlock(VariableManifest field, CodeBlock schema, @Nullable String doc) {
        if (field.nullable()) {
            CodeBlock nullableSchema;
            if (isAvroUnion(field.type())) {
                // Multi-branch union: prepend null to the flat union to avoid nested unions.
                nullableSchema = CodeBlock.of("$T.createNullableUnion($L)", SchemaSupport.class, schema);
            } else {
                nullableSchema = CodeBlock.of("$T.createNullableSchema($L)", SchemaSupport.class, schema);
            }
            return CodeBlock.of("new $T($S, $L, $S, $T.NULL_DEFAULT_VALUE)",
                    Schema.Field.class, field.name(), nullableSchema, doc, Schema.Field.class);
        }
        var defaultValue = defaultValueOf(field);
        if (defaultValue.isPresent()) {
            return CodeBlock.of("new $T($S, $L, $S, $L)", Schema.Field.class, field.name(), schema, doc,
                    defaultLiteral(defaultValue.get()));
        }
        return doc != null
                ? CodeBlock.of("new $T($S, $L, $S, null)", Schema.Field.class, field.name(), schema, doc)
                : CodeBlock.of("new $T($S, $L)", Schema.Field.class, field.name(), schema);
    }

    private static CodeBlock defaultLiteral(Object value) {
        return switch (value) {
            case String string -> CodeBlock.of("$S", string);
            case Long number -> CodeBlock.of("$LL", number);
            case Float number -> CodeBlock.of("$LF", number);
            case Double number -> CodeBlock.of("$LD", number);
            case List<?> ignored -> CodeBlock.of("$T.of()", List.class);
            default -> CodeBlock.of("$L", value);
        };
    }

    private static CodeBlock wrapWithAliasesIfPresent(VariableManifest field, CodeBlock fieldBlock) {
        return withAliases(fieldBlock, previousNamesOf(field));
    }

    private static CodeBlock withAliases(CodeBlock schemaOrField, List<String> previousNames) {
        var aliases = previousNames.stream().filter(AvroSupport::isAvroName).toList();
        if (aliases.isEmpty()) {
            return schemaOrField;
        }
        return CodeBlock.of("$T.withAliases($L, $L)", SchemaSupport.class, schemaOrField,
                aliases.stream().map(alias -> CodeBlock.of("$S", alias)).collect(CodeBlock.joining(", ")));
    }

    private static CodeBlock wrapWithSampleIfPresent(VariableManifest field, CodeBlock fieldBlock) {
        return field.getAnnotation(Example.class)
                .map(example -> CodeBlock.of("$T.withSample($L, $S)",
                        SchemaSupport.class,
                        fieldBlock,
                        example.value().value()))
                .orElse(fieldBlock);
    }

    private CodeBlock maybeArray(VariableManifest field, boolean preserveSingleValueRecords, @Nullable Schema avscSchema) {
        var decimalAnnotation = field.getAnnotation(Decimal.class).map(AnnotationManifest::value).orElse(null);
        return field.type().is(List.class)
                ? CodeBlock.of("$T.createArray($L)", Schema.class,
                        maybeNested(field.type().parameters().getFirst(), preserveSingleValueRecords, arrayItemSchemaOf(avscSchema), decimalAnnotation))
                : maybeNested(field.type(), preserveSingleValueRecords, avscSchema, decimalAnnotation);
    }

    private CodeBlock maybeNested(TypeManifest type, boolean preserveSingleValueRecords, @Nullable Schema avscSchema) {
        return maybeNested(type, preserveSingleValueRecords, avscSchema, null);
    }

    private CodeBlock maybeNested(TypeManifest type, boolean preserveSingleValueRecords, @Nullable Schema avscSchema, @Nullable Decimal decimalAnnotation) {
        return isNestedRecord(type)
                ? CodeBlock.of("$L.createSchema()", schemaFactoryFieldName(type))
                : createSchema(type, preserveSingleValueRecords, avscSchema, decimalAnnotation);
    }

    private static @Nullable Schema fieldSchemaOf(@Nullable Schema avscSchema, String fieldName) {
        if (avscSchema == null || avscSchema.getType() != Schema.Type.RECORD) {
            return null;
        }
        var field = avscSchema.getField(fieldName);
        return field == null ? null : field.schema();
    }

    private static @Nullable Schema arrayItemSchemaOf(@Nullable Schema avscSchema) {
        if (avscSchema == null) {
            return null;
        }
        var arraySchema = avscSchema.getType() == Schema.Type.UNION
                ? avscSchema.getTypes().stream()
                        .filter(schema -> schema.getType() == Schema.Type.ARRAY)
                        .findFirst()
                        .orElse(null)
                : avscSchema;
        return arraySchema != null && arraySchema.getType() == Schema.Type.ARRAY
                ? arraySchema.getElementType()
                : null;
    }


    private OutputTargetFileOutput newFileWriter() {
        return new OutputTargetFileOutput(context, AVRO_PACKAGE_SUFFIX, OutputTarget.MAIN);
    }

    private boolean isAvscContractInterface(TypeManifest event) {
        return event.asElement() != null && event.asElement().getAnnotation(Avsc.class) != null;
    }

    private static String schemaFactorySimpleName(TypeManifest type) {
        return "%sSchemaFactory".formatted(AvroSupport.generatedName(type));
    }

    private static String schemaFactoryFieldName(TypeManifest type) {
        return uncapitalize(schemaFactorySimpleName(type));
    }

    static ClassName schemaFactoryClassName(TypeManifest type) {
        return ClassName.get(type.packageName() + "." + AVRO_PACKAGE_SUFFIX, capitalize(schemaFactoryFieldName(type)));
    }
}
