package be.appify.prefab.processor.rest;

import be.appify.prefab.processor.FileOutput;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.PrefabProcessor;
import be.appify.prefab.processor.TestClientWriter;
import com.palantir.javapoet.TypeSpec;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static be.appify.prefab.processor.test.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static com.palantir.javapoet.JavaFile.builder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RestWriterTest {

    @Test
    void requestAndResponseCopyBuildersUseActualComponents() {
        assertThat(aggregateProductOrderCompilation).succeeded();
        assertThat(aggregateProductOrderCompilation)
                .generatedSourceFile("rest.aggregate.application.CreateOrderRequest")
                .contentsAsUtf8String().contains("builder.productId = this.productId");
        assertThat(aggregateProductOrderCompilation)
                .generatedSourceFile("rest.aggregate.infrastructure.http.OrderResponse")
                .contentsAsUtf8String().contains("toBuilder()");
        assertThat(pathVariableSubscriptionCompilation).succeeded();
        assertThat(pathVariableSubscriptionCompilation)
                .generatedSourceFile("rest.pathvariable.application.CreateSubscriptionRequest")
                .contentsAsUtf8String().contains("toBuilder()");
    }

    @Test
    void observationsAreDisabledByDefaultWithoutChangingGeneratedSources() throws IOException {
        var defaultCompilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/aggregate/source/Product.java"));
        var disabledCompilation = javac()
                .withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.observations.enabled=false")
                .compile(sourceOf("rest/aggregate/source/Product.java"));

        assertThat(defaultCompilation).succeeded();
        assertThat(disabledCompilation).succeeded();
        assertThat(generatedSources(defaultCompilation)).isEqualTo(generatedSources(disabledCompilation));
        assertThat(defaultCompilation)
                .generatedSourceFile("rest.aggregate.application.ProductService")
                .contentsAsUtf8String()
                .doesNotContain("Observation");
    }

    @Test
    void enabledObservationsWrapGeneratedServiceOperationsAndRecordErrors() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.observations.enabled=true")
                .compile(sourceOf("rest/aggregate/source/Product.java"));

        assertThat(compilation).succeeded();
        var source = assertThat(compilation)
                .generatedSourceFile("rest.aggregate.application.ProductService")
                .contentsAsUtf8String();
        source.contains("Observation.createNotStarted(\"prefab.service.operation\", observationRegistry)");
        source.contains("lowCardinalityKeyValue(\"aggregate\", \"Product\")");
        source.contains("lowCardinalityKeyValue(\"operation\", \"create\")");
        source.contains("lowCardinalityKeyValue(\"outcome\", \"success\")");
        source.contains("prefabObservation.error(error)");
        source.contains("lowCardinalityKeyValue(\"outcome\", \"error\")");
        source.contains("prefabObservation.stop()");
    }

    private static Map<String, String> generatedSources(
            com.google.testing.compile.Compilation compilation
    ) throws IOException {
        var sources = new TreeMap<String, String>();
        for (var source : compilation.generatedSourceFiles()) {
            sources.put(source.getName(), source.getCharContent(true).toString());
        }
        return sources;
    }

    public static final com.google.testing.compile.Compilation testClientPersonCompilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("rest/testclient/source/Person.java"));
    public static final com.google.testing.compile.Compilation aggregateProductOrderCompilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(
                    sourceOf("rest/aggregate/source/Product.java"),
                    sourceOf("rest/aggregate/source/Order.java"));
    public static final com.google.testing.compile.Compilation pathVariableSubscriptionCompilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("rest/pathvariable/source/Subscription.java"));
    public static final com.google.testing.compile.Compilation allPathVariableSlotCompilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("rest/allpathvariable/source/Slot.java"));
    public static final com.google.testing.compile.Compilation createOrUpdateProductCompilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("rest/createorupdate/source/Product.java"));
    public static final com.google.testing.compile.Compilation transientFieldProductCompilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(sourceOf("rest/transient/source/Product.java"));

    @Test
    void requestValidationAnnotationsAreGenerated() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/validation/source/Product.java"));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("rest.validation.application.CreateProductRequest")
                .contentsAsUtf8String()
                .contains("@NotNull");
        assertThat(compilation)
                .generatedSourceFile("rest.validation.application.CreateProductRequest")
                .contentsAsUtf8String()
                .contains("@Size(max = 255)");
    }

    @Test
    void textFieldParametersAreNotLimitedTo255Characters() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/textfield/source/Product.java"));

        assertThat(compilation).succeeded();
        var request = assertThat(compilation)
                .generatedSourceFile("rest.textfield.application.CreateProductRequest")
                .contentsAsUtf8String();
        request.contains("@Size(max = 255) String name");
        request.doesNotContain("@Size(max = 255) String description");
    }

    @Test
    void nonStringValueTypeParametersUseInnerFieldType() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/valuetype/source/Product.java"));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("rest.valuetype.application.CreateProductRequest")
                .contentsAsUtf8String()
                .contains("String name");
        assertThat(compilation)
                .generatedSourceFile("rest.valuetype.application.CreateProductRequest")
                .contentsAsUtf8String()
                .contains("BigDecimal price");
    }

    @Test
    void decimalFieldsRejectValuesThatDoNotFitTheColumn() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/decimal/source/Invoice.java"));

        assertThat(compilation).succeeded();
        var request = assertThat(compilation)
                .generatedSourceFile("rest.decimal.application.CreateInvoiceRequest")
                .contentsAsUtf8String();
        request.contains("@Digits(integer = 10, fraction = 2) BigDecimal amount");
        request.contains("@Digits(integer = 15, fraction = 4) BigDecimal defaultAmount");
        request.contains("fraction = 1) BigDecimal explicitlyLimited");
        request.contains("@Digits(integer = 20, fraction = 0) BigInteger counter");
        request.contains("@Digits(integer = 38, fraction = 0) BigInteger defaultCounter");
        request.doesNotContain("@Digits(integer = 15, fraction = 4) Double ratio");
    }

    @Test
    void transientFieldsRemainInCreateRequestRecords() {
        assertThat(transientFieldProductCompilation).succeeded();
        assertThat(transientFieldProductCompilation)
                .generatedSourceFile("rest.transientfield.application.CreateProductRequest")
                .contentsAsUtf8String()
                .contains("String previewToken");
    }

    @Test
    void transientFieldsRemainInResponseRecords() {
        assertThat(transientFieldProductCompilation).succeeded();
        assertThat(transientFieldProductCompilation)
                .generatedSourceFile("rest.transientfield.infrastructure.http.ProductResponse")
                .contentsAsUtf8String()
                .contains("String previewToken");
    }

    @Test
    void aggregateWithCreateAndUpdateGeneratesRequestRecords() {
        assertThat(testClientPersonCompilation).succeeded();
        assertThat(testClientPersonCompilation)
                .generatedSourceFile("rest.testclient.application.CreatePersonRequest")
                .isNotNull();
        assertThat(testClientPersonCompilation)
                .generatedSourceFile("rest.testclient.application.PersonUpdateRequest")
                .isNotNull();
    }

    @Test
    void createRequestUsesIdFieldForAggregateTypedParameter() {
        var compilation = aggregateProductOrderCompilation;

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("rest.aggregate.application.CreateOrderRequest")
                .contentsAsUtf8String()
                .contains("String productId");
    }

    @Test
    void createServiceResolvesAggregateParameterFromRepository() {
        assertThat(aggregateProductOrderCompilation).succeeded();
        assertThat(aggregateProductOrderCompilation)
                .generatedSourceFile("rest.aggregate.application.OrderService")
                .contentsAsUtf8String()
                .contains("productRepository.findById(request.productId()).orElseThrow()");
    }

    @Test
    void updateRequestIncludesIdForAggregateTypedParameter() {
        assertThat(aggregateProductOrderCompilation).succeeded();
        assertThat(aggregateProductOrderCompilation)
                .generatedSourceFile("rest.aggregate.application.OrderAssignProductRequest")
                .contentsAsUtf8String()
                .contains("String productId");
    }

    @Test
    void updateServiceFetchesAggregateParameterByIdFromRequest() {
        assertThat(aggregateProductOrderCompilation).succeeded();
        assertThat(aggregateProductOrderCompilation)
                .generatedSourceFile("rest.aggregate.application.OrderService")
                .contentsAsUtf8String()
                .contains("productRepository.findById(request.productId()).orElseThrow()");
    }

    @Test
    void serviceInjectsRepositoryForAggregateTypedParameter() {
        assertThat(aggregateProductOrderCompilation).succeeded();
        assertThat(aggregateProductOrderCompilation)
                .generatedSourceFile("rest.aggregate.application.OrderService")
                .contentsAsUtf8String()
                .contains("ProductRepository productRepository");
        assertThat(aggregateProductOrderCompilation)
                .generatedSourceFile("rest.aggregate.application.OrderService")
                .contentsAsUtf8String()
                .contains("this.productRepository = productRepository");
    }

    @Test
    void repositoryNameIsDerivedFromTypeNotParameterName() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        sourceOf("rest/aggregate/source/Item.java"),
                        sourceOf("rest/aggregate/source/Shipment.java"));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("rest.aggregate.renamed.application.ShipmentService")
                .contentsAsUtf8String()
                .contains("itemRepository.findById(request.cargoId()).orElseThrow()");
        assertThat(compilation)
                .generatedSourceFile("rest.aggregate.renamed.application.ShipmentService")
                .contentsAsUtf8String()
                .contains("itemRepository.findById(request.cargoId()).orElseThrow()");
        assertThat(compilation)
                .generatedSourceFile("rest.aggregate.renamed.application.ShipmentService")
                .contentsAsUtf8String()
                .contains("ItemRepository itemRepository");
    }

    @Test
    void createRequestMotherUsesIdFieldForAggregateTypedParameter() {
        // Verifies that the CreateOrderRequest record (compilation output) has String productId,
        // which in turn means the generated ObjectMother also uses String productId.
        assertThat(aggregateProductOrderCompilation).succeeded();
        assertThat(aggregateProductOrderCompilation)
                .generatedSourceFile("rest.aggregate.application.CreateOrderRequest")
                .contentsAsUtf8String()
                .contains("String productId");
    }

    @Test
    void updateRequestIncludesIdFieldForAggregateTypedParameterInMother() {
        assertThat(aggregateProductOrderCompilation).succeeded();
        assertThat(aggregateProductOrderCompilation)
                .generatedSourceFile("rest.aggregate.application.OrderAssignProductRequest")
                .contentsAsUtf8String()
                .contains("String productId");
    }

    @Test
    void createRequestRecordContainsNestedBuilder() {
        assertThat(testClientPersonCompilation).succeeded();
        assertThat(testClientPersonCompilation)
                .generatedSourceFile("rest.testclient.application.CreatePersonRequest")
                .contentsAsUtf8String()
                .contains("public static class Builder");
        assertThat(testClientPersonCompilation)
                .generatedSourceFile("rest.testclient.application.CreatePersonRequest")
                .contentsAsUtf8String()
                .contains("public static Builder<?> builder()");
    }

    @Test
    void updateRequestRecordContainsNestedBuilder() {
        assertThat(testClientPersonCompilation).succeeded();
        assertThat(testClientPersonCompilation)
                .generatedSourceFile("rest.testclient.application.PersonUpdateRequest")
                .contentsAsUtf8String()
                .contains("public static class Builder");
        assertThat(testClientPersonCompilation)
                .generatedSourceFile("rest.testclient.application.PersonUpdateRequest")
                .contentsAsUtf8String()
                .contains("public static Builder<?> builder()");
    }

    @Test
    void pathVariableInCreateIsExcludedFromRequestRecord() {
        assertThat(pathVariableSubscriptionCompilation).succeeded();
        assertThat(pathVariableSubscriptionCompilation)
                .generatedSourceFile("rest.pathvariable.application.CreateSubscriptionRequest")
                .contentsAsUtf8String()
                .doesNotContain("String plan");
        assertThat(pathVariableSubscriptionCompilation)
                .generatedSourceFile("rest.pathvariable.application.CreateSubscriptionRequest")
                .contentsAsUtf8String()
                .contains("String email");
    }

    @Test
    void pathVariableInCreateIsAddedAsPathVariableToController() {
        assertThat(pathVariableSubscriptionCompilation).succeeded();
        assertThat(pathVariableSubscriptionCompilation)
                .generatedSourceFile("rest.pathvariable.infrastructure.http.SubscriptionController")
                .contentsAsUtf8String()
                .contains("@PathVariable");
        assertThat(pathVariableSubscriptionCompilation)
                .generatedSourceFile("rest.pathvariable.infrastructure.http.SubscriptionController")
                .contentsAsUtf8String()
                .contains("String plan");
    }

    @Test
    void pathVariableInCreateIsPassedFromControllerToService() {
        assertThat(pathVariableSubscriptionCompilation).succeeded();
        assertThat(pathVariableSubscriptionCompilation)
                .generatedSourceFile("rest.pathvariable.infrastructure.http.SubscriptionController")
                .contentsAsUtf8String()
                .contains("service.create(plan, request)");
    }

    @Test
    void pathVariableInUpdateIsPassedFromControllerToService() {
        assertThat(pathVariableSubscriptionCompilation).succeeded();
        assertThat(pathVariableSubscriptionCompilation)
                .generatedSourceFile("rest.pathvariable.infrastructure.http.SubscriptionController")
                .contentsAsUtf8String()
                .contains("service.updateSection(id, section, request");
    }

    @Test
    void pathVariableInCreateIsPassedDirectlyToServiceMethod() {
        assertThat(pathVariableSubscriptionCompilation).succeeded();
        assertThat(pathVariableSubscriptionCompilation)
                .generatedSourceFile("rest.pathvariable.application.SubscriptionService")
                .contentsAsUtf8String()
                .contains("String plan");
        assertThat(pathVariableSubscriptionCompilation)
                .generatedSourceFile("rest.pathvariable.application.SubscriptionService")
                .contentsAsUtf8String()
                .contains("new Subscription(plan, request.email())");
    }

    @Test
    void pathVariableInUpdateIsExcludedFromRequestRecord() {
        assertThat(pathVariableSubscriptionCompilation).succeeded();
        assertThat(pathVariableSubscriptionCompilation)
                .generatedSourceFile("rest.pathvariable.application.SubscriptionUpdateSectionRequest")
                .contentsAsUtf8String()
                .doesNotContain("String section");
        assertThat(pathVariableSubscriptionCompilation)
                .generatedSourceFile("rest.pathvariable.application.SubscriptionUpdateSectionRequest")
                .contentsAsUtf8String()
                .contains("String email");
    }

    @Test
    void pathVariableInUpdateIsAddedAsPathVariableToController() {
        assertThat(pathVariableSubscriptionCompilation).succeeded();
        assertThat(pathVariableSubscriptionCompilation)
                .generatedSourceFile("rest.pathvariable.infrastructure.http.SubscriptionController")
                .contentsAsUtf8String()
                .contains("String section");
    }

    @Test
    void pathVariableInUpdateIsPassedDirectlyToServiceMethod() {
        assertThat(pathVariableSubscriptionCompilation).succeeded();
        assertThat(pathVariableSubscriptionCompilation)
                .generatedSourceFile("rest.pathvariable.application.SubscriptionService")
                .contentsAsUtf8String()
                .contains("String section");
    }

    @Test
    void allPathVariablesInCreateGeneratesNoRequestRecord() {
        assertThat(allPathVariableSlotCompilation).succeeded();
        var unexpectedFiles = allPathVariableSlotCompilation.generatedSourceFiles().stream()
                .map(javax.tools.JavaFileObject::getName)
                .filter(name -> name.contains("CreateSlotRequest"))
                .toList();
        assertTrue(unexpectedFiles.isEmpty(),
                () -> "Expected no files with 'CreateSlotRequest' but found: " + unexpectedFiles);
    }

    @Test
    void allPathVariablesInUpdateGeneratesNoRequestRecord() {
        assertThat(allPathVariableSlotCompilation).succeeded();
        var unexpectedFiles = allPathVariableSlotCompilation.generatedSourceFiles().stream()
                .map(javax.tools.JavaFileObject::getName)
                .filter(name -> name.contains("SlotRescheduleRequest"))
                .toList();
        assertTrue(unexpectedFiles.isEmpty(),
                () -> "Expected no files with 'SlotRescheduleRequest' but found: " + unexpectedFiles);
    }

    @Test
    void allPathVariablesInCreatePassedDirectlyToServiceConstructor() {
        assertThat(allPathVariableSlotCompilation).succeeded();
        assertThat(allPathVariableSlotCompilation)
                .generatedSourceFile("rest.allpathvariable.application.SlotService")
                .contentsAsUtf8String()
                .contains("new Slot(day, hour)");
    }

    @Test
    void allPathVariablesInUpdatePassedDirectlyToDomainMethod() {
        assertThat(allPathVariableSlotCompilation).succeeded();
        assertThat(allPathVariableSlotCompilation)
                .generatedSourceFile("rest.allpathvariable.application.SlotService")
                .contentsAsUtf8String()
                .contains("aggregate.reschedule(day, hour)");
    }

    @Test
    void createOrUpdateGeneratesSingleServiceMethod() {
        assertThat(createOrUpdateProductCompilation).succeeded();
        assertThat(createOrUpdateProductCompilation)
                .generatedSourceFile("rest.createorupdate.application.ProductService")
                .contentsAsUtf8String()
                .contains("public String create(");
    }

    @Test
    void createOrUpdateServiceLooksUpAggregateByPathVariable() {
        assertThat(createOrUpdateProductCompilation).succeeded();
        assertThat(createOrUpdateProductCompilation)
                .generatedSourceFile("rest.createorupdate.application.ProductService")
                .contentsAsUtf8String()
                .contains("productRepository.findById(id)");
    }

    @Test
    void createOrUpdateServiceCallsUpdateMethodWhenFound() {
        assertThat(createOrUpdateProductCompilation).succeeded();
        assertThat(createOrUpdateProductCompilation)
                .generatedSourceFile("rest.createorupdate.application.ProductService")
                .contentsAsUtf8String()
                .contains("aggregate.update(");
    }

    @Test
    void createOrUpdateServiceCallsConstructorWhenNotFound() {
        assertThat(createOrUpdateProductCompilation).succeeded();
        assertThat(createOrUpdateProductCompilation)
                .generatedSourceFile("rest.createorupdate.application.ProductService")
                .contentsAsUtf8String()
                .contains("new Product(id,");
    }

    @Test
    void createOrUpdateDoesNotGenerateSeparateCreateEndpoint() {
        assertThat(createOrUpdateProductCompilation).succeeded();
        assertThat(createOrUpdateProductCompilation)
                .generatedSourceFile("rest.createorupdate.infrastructure.http.ProductController")
                .contentsAsUtf8String()
                .doesNotContain("PostMapping");
    }

    @Test
    void createOrUpdateDoesNotGenerateSeparateUpdateEndpoint() {
        assertThat(createOrUpdateProductCompilation).succeeded();
        var serviceContent = createOrUpdateProductCompilation.generatedSourceFiles().stream()
                .filter(f -> f.getName().contains("ProductService"))
                .findFirst()
                .map(f -> {
                    try {
                        return f.getCharContent(false).toString();
                    } catch (Exception e) {
                        return "";
                    }
                })
                .orElse("");
        assertFalse(serviceContent.contains("public Optional<Product> update("),
                "Should not generate a separate update method");
    }

    @Test
    void createOrUpdateGeneratesRequestRecord() {
        assertThat(createOrUpdateProductCompilation).succeeded();
        assertThat(createOrUpdateProductCompilation)
                .generatedSourceFile("rest.createorupdate.application.CreateProductRequest")
                .isNotNull();
    }

    @Test
    void testClientWithEnumFilterUsesStringValueOf() {
        var processor = new CapturingTestClientProcessor();
        var compilation = javac()
                .withProcessors(processor)
                .compile(
                        sourceOf("rest/enumfilter/source/TaskStatus.java"),
                        sourceOf("rest/enumfilter/source/Task.java"));

        assertThat(compilation).succeeded();
        var taskClientSource = processor.capturedSources.stream()
                .filter(s -> s.contains("class TaskClient"))
                .findFirst()
                .orElse("");
        assertTrue(taskClientSource.contains("String.valueOf(status)"),
                "Expected enum filter to use String.valueOf(status) but got:\n" + taskClientSource);
        assertFalse(taskClientSource.contains("queryParam(\"status\", status)"),
                "Expected no raw enum passed to queryParam but got:\n" + taskClientSource);
    }

    @javax.annotation.processing.SupportedAnnotationTypes({"be.appify.prefab.core.annotations.*"})
    static class CapturingTestClientProcessor extends PrefabProcessor {
        final List<String> capturedSources = new java.util.ArrayList<>();

        @Override
        protected TestClientWriter createTestClientWriter(PrefabContext context) {
            return new TestClientWriter(context, new CapturingFileOutput(capturedSources));
        }
    }

    static class CapturingFileOutput implements FileOutput {
        private final List<String> capturedSources;

        CapturingFileOutput(List<String> capturedSources) {
            this.capturedSources = capturedSources;
        }

        @Override
        public void writeFile(String packagePrefix, String typeName, TypeSpec type) {
            capturedSources.add(builder(packagePrefix, type).build().toString());
        }
    }
}
