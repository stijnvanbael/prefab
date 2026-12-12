package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.audit.AuditContextProvider;
import be.appify.prefab.core.problem.NotFoundException;
import be.appify.prefab.core.spring.EnablePrefab;
import be.appify.prefab.core.spring.StorageService;
import be.appify.prefab.core.tenant.TenantContextProvider;
import be.appify.prefab.processor.frontend.FrontendPlugin;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.google.testing.compile.JavaFileObjects;
import io.micrometer.observation.ObservationRegistry;
import java.util.ArrayList;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

class NoRestApplicationIntegrationTest {
    @Test
    void groupedAndPairedOperationsDoNotResolveRestEndpoints() {
        var ordinary = """
                package test.norest;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Update;
                import org.springframework.data.annotation.Id;
                @Aggregate public record Product(@Id String id, String name) {
                    @Update public Product rename(String name) { return new Product(id, name); }
                }
                """;
        var upsert = """
                package test.norest;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.*;
                import org.springframework.data.annotation.Id;
                @Aggregate public record Product(@Id String id, String name) {
                    @Create @CreateOrUpdate(update = "rename", lookupKey = "id") public Product {}
                    @Update public Product rename(String name) { return new Product(id, name); }
                }
                """;
        var polymorphic = """
                package test.norest;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.*;
                import org.springframework.data.annotation.Id;
                @Aggregate public sealed interface Product permits Product.Book, Product.Game {
                    record Book(@Id String id, String name) implements Product {
                        @Update @RequestGroup("rename") public Book rename(String name) { return new Book(id, name); }
                    }
                    record Game(@Id String id, String name) implements Product {
                        @Update @RequestGroup("rename") public Game rename(String name) { return new Game(id, name); }
                    }
                }
                """;
        // A standalone operation reads its route to infer service keys (decision-025); these two never do
        assertThat(compileWithoutRest(ordinary)).succeeded();
        try (var endpoints = mockStatic(RestEndpointSettings.class)) {
            assertThat(compileWithoutRest(polymorphic)).succeeded();
            assertThat(compileWithoutRest(upsert)).succeeded();
            endpoints.verifyNoInteractions();
        }
    }

    @Test
    void upsertServiceBindingDoesNotDependOnRestMethodOrPathSuffix() throws Exception {
        var source = """
                package test.norest;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Product(@Id String id, String name) {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "%s", path = "/{id}/%s")
                    public Product {}
                    @Update
                    @RestEndpoint(operation = Update.class, method = "%s", path = "/%s")
                    public Product rename(String name) { return new Product(id, name); }
                }
                """;
        var first = compileWithoutRest(source.formatted("PUT", "first", "PUT", "first"));
        var second = compileWithoutRest(source.formatted("POST", "second", "PATCH", "different"));

        assertThat(first).succeeded();
        assertThat(second).succeeded();
        var serviceName = "test.norest.application.ProductService";
        assertThat(first.generatedSourceFile(serviceName).orElseThrow().getCharContent(false).toString())
                .isEqualTo(second.generatedSourceFile(serviceName).orElseThrow().getCharContent(false).toString())
                .contains("productRepository.findById(id)", "aggregate.rename(");
        var requestName = "test.norest.application.CreateProductRequest";
        assertThat(first.generatedSourceFile(requestName).orElseThrow().getCharContent(false).toString())
                .isEqualTo(second.generatedSourceFile(requestName).orElseThrow().getCharContent(false).toString());
    }

    @Test
    void upsertServiceCanBeGeneratedWithoutAnyRestRoute() {
        var source = """
                package test.norest;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Product(@Id String id, String name) {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    public Product {}
                    @Update
                    public Product rename(String name) { return new Product(id, name); }
                }
                """;
        var compilation = compileWithoutRest(source);

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.norest.application.ProductService")
                .contentsAsUtf8String().contains("findById(id)");
        assertThat(compilation).generatedSourceFile("test.norest.application.CreateProductRequest")
                .contentsAsUtf8String().doesNotContain("String id");
    }

    @Test
    void invalidUpsertBindingIsReportedWithoutRest() {
        var source = """
                package test.norest;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Product(@Id String id, String name) {
                    @Create
                    @CreateOrUpdate(update = "missing", lookupKey = "id")
                    public Product {}
                }
                """;
        var compilation = compileWithoutRest(source);

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("[@CreateOrUpdate] update must name exactly one @Update method");
    }

    @Test
    void upsertAcceptsSingleStringValueLookupKey() {
        var source = """
                package test.norest;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.service.Reference;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Product(@Id Reference<Product> id, String name) {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    public Product {}
                    @Update
                    public Product rename(String name) { return new Product(id, name); }
                }
                """;
        var compilation = compileWithoutRest(source);

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.norest.application.ProductService")
                .contentsAsUtf8String().contains("new Reference<Product>(id)");
    }

    @Test
    void rejectsUnsupportedLookupKeyType() {
        var source = """
                package test.norest;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Product(@Id String id, String name) {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    public Product(long id, String name) { this(Long.toString(id), name); }
                    @Update
                    public Product rename(String name) { return new Product(id, name); }
                }
                """;
        var compilation = compileWithoutRest(source);

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("lookup and path keys must be String");
    }

    @Test
    void rejectsAsynchronousUpdateInUpsert() {
        var source = """
                package test.norest;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.AsyncCommit;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Product(@Id String id, String name) {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    public Product {}
                    @AsyncCommit
                    @Update
                    public Product rename(String name) { return new Product(id, name); }
                }
                """;
        var compilation = compileWithoutRest(source);

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("asynchronous create or update operations cannot be combined");
    }

    @Test
    void upsertReconstructsAuditFieldsForCreateAndUpdate() throws Exception {
        var source = """
                package test.norest;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.audit.CreatedAt;
                import be.appify.prefab.core.annotations.audit.LastModifiedAt;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import java.time.Instant;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Product(@Id String id, String name, @CreatedAt Instant createdAt,
                                      @LastModifiedAt Instant modifiedAt) {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    public Product(String id, String name) { this(id, name, null, null); }
                    @Update
                    public Product rename(String name) { return new Product(id, name, createdAt, modifiedAt); }
                }
                """;
        var compilation = compileWithoutRest(source);

        assertThat(compilation).succeeded();
        assertThat(compilation.generatedSourceFile("test.norest.application.ProductService")
                .orElseThrow().getCharContent(false).toString())
                .contains("aggregate.createdAt()", "var auditTimestamp = Instant.now()",
                        "new Product(aggregate.id(), aggregate.name(), auditTimestamp, auditTimestamp)");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void upsertRespectsTenantOnBothBranches(boolean audited) throws Exception {
        var source = """
                package test.norest;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.TenantId;
                import be.appify.prefab.core.annotations.audit.CreatedAt;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import java.time.Instant;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Product(@Id String id, String name, @TenantId String tenantId%s) {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    public Product(String id, String name) { this(id, name, null%s); }
                    @Update
                    public Product rename(String name) { return new Product(id, name, tenantId%s); }
                }
                """.formatted(audited ? ", @CreatedAt Instant createdAt" : "",
                        audited ? ", null" : "", audited ? ", createdAt" : "");
        var compilation = compileWithoutRest(source);
        assertThat(compilation).succeeded();
        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var product = loader.loadClass("test.norest.Product");
        var request = loader.loadClass("test.norest.application.CreateProductRequest");
        var repositoryType = loader.loadClass("test.norest.application.ProductRepository");
        var serviceType = loader.loadClass("test.norest.application.ProductService");
        var existing = new AtomicReference<Object>();
        var saved = new AtomicReference<Object>();
        var saves = new AtomicInteger();
        var repository = mock(repositoryType, invocation -> switch (invocation.getMethod().getName()) {
            case "findById" -> Optional.ofNullable(existing.get());
            case "save" -> {
                saves.incrementAndGet();
                saved.set(invocation.getArgument(0));
                yield saved.get();
            }
            default -> org.mockito.Answers.RETURNS_DEFAULTS.answer(invocation);
        });
        var constructor = serviceType.getConstructors()[0];
        var arguments = java.util.Arrays.stream(constructor.getParameterTypes())
                .map(type -> type.equals(repositoryType) ? repository
                        : type.equals(TenantContextProvider.class) ? (TenantContextProvider) () -> Optional.of("tenant-a")
                        : type.equals(AuditContextProvider.class) ? mock(AuditContextProvider.class)
                        : type.equals(ObservationRegistry.class) ? ObservationRegistry.NOOP
                        : mock(type))
                .toArray();
        var service = constructor.newInstance(arguments);
        var create = serviceType.getMethod("create", String.class, request);
        var input = request.getConstructors()[0].newInstance("updated");

        assertThat(create.invoke(service, "id-1", input)).isEqualTo("id-1");
        assertThat(product.getMethod("tenantId").invoke(saved.get())).isEqualTo("tenant-a");
        existing.set(saved.get());
        assertThat(create.invoke(service, "id-1", input)).isEqualTo("id-1");
        assertThat(saves).hasValue(2);
        existing.set(audited
                ? product.getConstructor(String.class, String.class, String.class, java.time.Instant.class)
                        .newInstance("id-1", "other", "tenant-b", java.time.Instant.now())
                : product.getConstructor(String.class, String.class, String.class)
                        .newInstance("id-1", "other", "tenant-b"));

        assertThatThrownBy(() -> create.invoke(service, "id-1", input)).hasCauseInstanceOf(NotFoundException.class);
        assertThat(saves).hasValue(2);
    }

    private static com.google.testing.compile.Compilation compileWithoutRest(String source) {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.removeIf(plugin -> plugin instanceof FrontendPlugin frontend && frontend.id().equals(Frontend.REST));
        return javac().withProcessors(new PrefabProcessor(plugins))
                .compile(JavaFileObjects.forSourceString("test.norest.Product", source));
    }

    @Test
    void generatedServiceStartsWithoutRestWebOrServletClasses() throws Exception {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.removeIf(plugin -> plugin instanceof FrontendPlugin frontend && frontend.id().equals(Frontend.REST));
        var compilation = javac().withProcessors(new PrefabProcessor(plugins)).compile(
                JavaFileObjects.forSourceString("test.norest.Item", """
                        package test.norest;
                        import be.appify.prefab.core.annotations.Aggregate;
                        import be.appify.prefab.core.annotations.operation.GetById;
                        import org.springframework.data.annotation.Id;
                        @Aggregate
                        @GetById
                        public record Item(@Id String id, String name) {}
                        """));

        assertThat(compilation).succeeded();
        assertThat(compilation.generatedSourceFile("test.norest.infrastructure.http.ItemController")).isEmpty();
        try (var filtered = new FilteredClassLoader("org.springframework.web", "jakarta.servlet", "be.appify.prefab.rest")) {
            var loader = new GeneratedClasses(compilation, filtered);
            var service = loader.loadClass("test.norest.application.ItemService");
            var repository = loader.loadClass("test.norest.application.ItemRepository");
            var runner = new ApplicationContextRunner().withClassLoader(loader)
                    .withUserConfiguration(Application.class)
                    .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
                    .withBean(ObservationRegistry.class, () -> ObservationRegistry.NOOP);
            withMock(runner, repository)
                    .withBean(service)
                    .run(context -> assertThat(context).hasNotFailed()
                            .hasSingleBean(StorageService.class)
                            .hasSingleBean(service));
        }
    }

    private static <T> ApplicationContextRunner withMock(ApplicationContextRunner runner, Class<T> type) {
        return runner.withBean(type, () -> mock(type));
    }

    @Configuration(proxyBeanMethods = false)
    @EnablePrefab
    static class Application {
    }

}
