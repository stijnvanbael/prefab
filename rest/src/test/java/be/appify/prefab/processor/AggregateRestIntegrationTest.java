package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.problem.NotFoundException;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.processor.frontend.FrontendPlugin;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;

import io.micrometer.observation.ObservationRegistry;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.lang.model.element.TypeElement;
import javax.tools.StandardLocation;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AggregateRestIntegrationTest {
    private static final String SOURCE = """
            package test.aggregate;
            
            import be.appify.prefab.core.annotations.Aggregate;
            import be.appify.prefab.core.annotations.Frontend;
            import be.appify.prefab.core.annotations.operation.Create;
            import be.appify.prefab.core.annotations.operation.GetById;
            import be.appify.prefab.core.annotations.operation.Update;
            import be.appify.prefab.core.annotations.rest.RestEndpoint;
            import org.springframework.data.annotation.Id;
            
            @Aggregate
            @GetById(frontends = Frontend.REST)
            public record Item(@Id String id, String name) {
                @Create
                public Item(String name) {
                    this("generated", name);
                }
            
                @Update(frontends = Frontend.REST)
                @RestEndpoint(operation = Update.class, method = "POST", path = "/rename")
                public Item rename(String name) {
                    return new Item(id, name);
                }
            }
            """;

    private static final String POLYMORPHIC_SOURCE = """
            package test.polymorphic;
            
            import be.appify.prefab.core.annotations.Aggregate;
            import be.appify.prefab.core.annotations.Exposure;
            import be.appify.prefab.core.annotations.Frontend;
            import be.appify.prefab.core.annotations.operation.Create;
            import be.appify.prefab.core.annotations.operation.RequestGroup;
            import be.appify.prefab.core.annotations.operation.Security;
            import be.appify.prefab.core.annotations.operation.Update;
            import org.springframework.data.annotation.Id;
            
            @Aggregate(%s)
            public sealed interface Shape permits Shape.Circle, Shape.Rectangle {
                record Circle(@Id String id, double size) implements Shape {
                    @RequestGroup("create") @Create(%s)
                    public Circle(double size) { this("circle", size); }
                    @RequestGroup("resize") @Update(%s)
                    public Circle resize(double size) { return new Circle(id, size); }
                }
                record Rectangle(@Id String id, double size) implements Shape {
                    @RequestGroup("create") @Create(%s)
                    public Rectangle(double size) { this("rectangle", size); }
                    @RequestGroup("resize") @Update(%s)
                    public Rectangle resize(double size) { return new Rectangle(id, size); }
                }
            }
            """;

    @Test
    void manifestAndOperationModelClientEntryPointsGenerateTheSameClients() throws Exception {
        assertClientEntryPointsMatch("test.aggregate.Item", SOURCE, "test/aggregate/ItemClient.java");
        assertClientEntryPointsMatch("test.polymorphic.Shape",
                POLYMORPHIC_SOURCE.formatted("", "", "", "", ""), "test/polymorphic/ShapeClient.java");
    }

    private static void assertClientEntryPointsMatch(String name, String source, String clientPath) throws Exception {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.removeIf(plugin -> plugin instanceof RestFrontendPlugin);
        plugins.add(new ManifestClientFrontend());

        var normal = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString(name, source));
        var manifest = javac().withProcessors(new PrefabProcessor(plugins))
                .compile(JavaFileObjects.forSourceString(name, source));

        assertThat(normal).succeeded();
        assertThat(manifest).succeeded();
        var normalClient = normal.generatedFile(StandardLocation.CLASS_OUTPUT, clientPath).orElseThrow();
        var manifestClient = manifest.generatedFile(StandardLocation.CLASS_OUTPUT, clientPath).orElseThrow();
        assertThat(manifestClient.getCharContent(false).toString())
                .isEqualTo(normalClient.getCharContent(false).toString());
    }

    private static final class ManifestClientFrontend extends RestFrontendPlugin {
        private PrefabContext context;

        @Override
        public void initContext(PrefabContext context) {
            super.initContext(context);
            this.context = context;
        }

        @Override
        public void writeTestSupport(AggregateOperations aggregate, List<Operation> exposed) {
            var source = (TypeElement) aggregate.source();
            var writer = new TestClientWriter(context);
            if (aggregate.isPolymorphic()) {
                writer.writePolymorphicTestSupport(
                        PolymorphicAggregateManifest.of(source, context.processingEnvironment()), exposed);
            } else {
                writer.writeTestSupport(AggregateManifest.from(source, context.processingEnvironment()), exposed);
            }
        }
    }

    @Test
    void upsertUsesParentAndAdditionalKeysAcrossAllGeneratedSurfaces() throws Exception {
        var parent = """
                package test.parent;
                import be.appify.prefab.core.annotations.Aggregate;
                import org.springframework.data.annotation.Id;
                @Aggregate public record Project(@Id String id) {}
                """;
        var child = """
                package test.parent;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Parent;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import be.appify.prefab.core.service.Reference;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Task(@Id String id, @Parent Reference<Project> project, String region, String title) {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}/{region}")
                    public Task {}
                    @Update
                    @RestEndpoint(operation = Update.class, path = "/{region}")
                    public Task rename(@be.appify.prefab.core.annotations.operation.ServiceKey String region, String title) {
                        return new Task(id, project, region, title);
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("test.parent.Project", parent),
                JavaFileObjects.forSourceString("test.parent.Task", child));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.parent.application.TaskService")
                .contentsAsUtf8String().contains("create(String projectId, String id, String region");
        assertThat(compilation).generatedSourceFile("test.parent.application.TaskService")
                .contentsAsUtf8String().contains("projectId.equals(aggregate.project().id())");
        assertThat(compilation).generatedSourceFile("test.parent.infrastructure.http.TaskController")
                .contentsAsUtf8String().contains("service.create(projectId, id, region, request)");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/parent/TaskClient.java")
                .contentsAsUtf8String().contains("\"/projects/{projectId}/tasks/{id}/{region}\", projectId, id, region");
        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var task = loader.loadClass("test.parent.Task");
        var repositoryType = loader.loadClass("test.parent.application.TaskRepository");
        var requestType = loader.loadClass("test.parent.application.CreateTaskRequest");
        var serviceType = loader.loadClass("test.parent.application.TaskService");
        var existing = new AtomicReference<Object>();
        var saved = new AtomicReference<Object>();
        var saves = new AtomicInteger();
        var repository = mock(
                repositoryType, invocation -> switch (invocation.getMethod().getName()) {
                    case "findById" -> Optional.ofNullable(existing.get());
                    case "save" -> {
                        saves.incrementAndGet();
                        saved.set(invocation.getArgument(0));
                        yield saved.get();
                    }
                    default -> org.mockito.Answers.RETURNS_DEFAULTS.answer(invocation);
                });
        var constructor = serviceType.getConstructors()[0];
        var dependencies = java.util.Arrays.stream(constructor.getParameterTypes())
                .map(type -> type.equals(repositoryType) ? repository
                        : type.equals(ObservationRegistry.class) ? ObservationRegistry.NOOP
                        : mock(type)).toArray();
        var service = constructor.newInstance(dependencies);
        var create = serviceType.getMethod("create", String.class, String.class, String.class, requestType);
        var request = requestType.getConstructor(String.class).newInstance("title");

        assertThat(create.invoke(service, "project-1", "task-1", "eu", request)).isEqualTo("task-1");
        assertThat(((Reference<?>) task.getMethod("project").invoke(saved.get())).id()).isEqualTo("project-1");
        existing.set(saved.get());
        assertThat(create.invoke(service, "project-1", "task-1", "eu", request)).isEqualTo("task-1");
        assertThat(saves).hasValue(2);
        existing.set(task.getConstructor(String.class, Reference.class, String.class, String.class)
                .newInstance("task-1", new Reference<>("other-project"), "eu", "old"));
        assertThatThrownBy(() -> create.invoke(service, "project-1", "task-1", "eu", request))
                .hasCauseInstanceOf(NotFoundException.class);
        assertThat(saves).hasValue(2);
    }

    @Test
    void upsertClientUsesRoutePlaceholderOrderForBodylessRequests() {
        var source = """
                package test.routeorder;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Item(@Id String id, String second, String first) {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}/{first}/{second}")
                    public Item {}
                    @Update
                    @RestEndpoint(operation = Update.class, path = "/{first}/{second}")
                    public Item rename(@be.appify.prefab.core.annotations.operation.ServiceKey String second,
                            @be.appify.prefab.core.annotations.operation.ServiceKey String first) {
                        return new Item(id, second, first);
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.routeorder.Item", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/routeorder/ItemClient.java")
                .contentsAsUtf8String().contains("\"/items/{id}/{first}/{second}\", id, first, second");
        assertThat(compilation).generatedSourceFile("test.routeorder.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("service.create(id, second, first)");
    }

    @Test
    void defaultPolicyGeneratesControllerResponseAndClient() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.aggregate.Item", SOURCE));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("create(");
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("getById(");
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("method = RequestMethod.POST");
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("path = \"/{id}/rename\"");
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("@PreAuthorize(\"isAuthenticated()\")");
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemResponse")
                .contentsAsUtf8String().contains("record ItemResponse");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/aggregate/ItemClient.java")
                .contentsAsUtf8String().contains("createItem(");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/aggregate/ItemClient.java")
                .contentsAsUtf8String().contains("/items/{id}/rename");
    }

    @Test
    void pairedCreateIsNotGeneratedForRestWhenUpdateSelectsAnotherFrontend() {
        var source = """
                package test.pairedfrontend;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Frontend;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.GetById;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;

                @Aggregate
                @GetById(frontends = Frontend.REST)
                public record Item(@Id String id, String name) {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    public Item {}

                    @Update(frontends = Frontend.MCP)
                    public Item rename(String name) { return new Item(id, name); }
                }
                """;
        var plugins = new ArrayList<>(ServiceLoader.load(PrefabPlugin.class, PrefabProcessor.class.getClassLoader())
                .stream()
                .map(ServiceLoader.Provider::get)
                .toList());
        plugins.add(new FrontendPlugin() {
            @Override
            public String id() {
                return Frontend.MCP;
            }
        });
        var compilation = javac().withProcessors(new PrefabProcessor(plugins))
                .compile(JavaFileObjects.forSourceString("test.pairedfrontend.Item", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.pairedfrontend.infrastructure.http.ItemController")
                .contentsAsUtf8String()
                .doesNotContain("service.create(");
        assertThat(compilation).generatedSourceFile("test.pairedfrontend.infrastructure.http.ItemController")
                .contentsAsUtf8String()
                .doesNotContain("createOrUpdate(");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/pairedfrontend/ItemClient.java")
                .contentsAsUtf8String()
                .doesNotContain("createItem(");
    }

    @Test
    void readClientUsesOperationModelAndRestEndpointOverrides() {
        var source = """
                package test.readclient;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Filter;
                import be.appify.prefab.core.annotations.operation.GetById;
                import be.appify.prefab.core.annotations.operation.GetList;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;

                @Aggregate
                @GetById
                @GetList
                @RestEndpoint(operation = GetById.class, path = "/lookup/{id}")
                @RestEndpoint(operation = GetList.class, path = "/search")
                public record Item(@Id String id, @Filter String name) {}
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.readclient.Item", source));

        assertThat(compilation).succeeded();
        var client = assertThat(compilation).generatedFile(
                StandardLocation.CLASS_OUTPUT, "test/readclient/ItemClient.java")
                .contentsAsUtf8String();
        client.contains("get(\"/items/lookup/{id}\", id)");
        client.contains("findItems");
        client.contains("get(\"/items/search\")");
        client.contains("request.queryParam(\"name\", name)");
    }

    @Test
    void deleteControllerAndClientUseOperationModelAndRestEndpointOverride() {
        var source = """
                package test.deleteclient;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Delete;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;

                @Aggregate
                @Delete
                @RestEndpoint(operation = Delete.class, method = "POST", path = "/{id}/retire")
                public record Item(@Id String id) {}
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.deleteclient.Item", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.deleteclient.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("method = RequestMethod.POST");
        var client = assertThat(compilation).generatedFile(
                StandardLocation.CLASS_OUTPUT, "test/deleteclient/ItemClient.java")
                .contentsAsUtf8String();
        client.contains("post(\"/items/{id}/retire\", id)");
        client.contains("whenDeletingItem");
        client.contains("givenItemDeleted");
    }

    @Test
    void disablingLookupPluginAlsoSuppressesRestLookupContributions() {
        var source = SOURCE.replace(
                "@Aggregate\n", """
                        @Aggregate
                        @be.appify.prefab.core.annotations.Generate(
                            plugin = be.appify.prefab.processor.rest.getbyid.GetByIdPlugin.class, enabled = false)
                        """);
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.aggregate.Item", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().doesNotContain("getById(");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/aggregate/ItemClient.java")
                .contentsAsUtf8String().doesNotContain("getItemById(");
        assertThat(compilation).generatedSourceFile("test.aggregate.application.ItemService")
                .contentsAsUtf8String().doesNotContain("getById(");
    }

    @Test
    void methodLevelDeleteRouteIsSharedByControllerAndClient() {
        var source = SOURCE.replace(
                """
                            @Update(frontends = Frontend.REST)
                        """, """
                            @be.appify.prefab.core.annotations.operation.Delete
                            @RestEndpoint(operation = be.appify.prefab.core.annotations.operation.Delete.class,
                                    method = "POST", path = "/{id}/remove")
                            public void remove() {}
                        
                            @Update(frontends = Frontend.REST)
                        """);
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.aggregate.Item", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("path = \"/{id}/remove\"");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/aggregate/ItemClient.java")
                .contentsAsUtf8String().contains("/items/{id}/remove");
    }

    @Test
    void autocompleteExposesOnlySelectedFieldsWithoutHidingTheirServices() {
        var source = SOURCE.replace(
                        "@Id String id, String name",
                        """
                                @Id String id,
                                @be.appify.prefab.core.annotations.operation.Autocomplete(frontends = Frontend.REST) String name,
                                @be.appify.prefab.core.annotations.operation.Autocomplete String category""")
                .replace("this(\"generated\", name);", "this(\"generated\", name, \"category\");")
                .replace("new Item(id, name);", "new Item(id, name, category);");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit")
                .compile(JavaFileObjects.forSourceString("test.aggregate.Item", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.aggregate.application.ItemService")
                .contentsAsUtf8String().contains("autocompleteByCategory(");
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("autocompleteByName(");
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().doesNotContain("autocompleteByCategory(");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/aggregate/ItemClient.java")
                .contentsAsUtf8String().contains("autocompleteByName(");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/aggregate/ItemClient.java")
                .contentsAsUtf8String().doesNotContain("autocompleteByCategory(");
    }

    @Test
    void autocompleteRouteOverrideIsUsedByControllerClientAndEndpointDiscovery() throws Exception {
        var source = SOURCE.replace(
                "@Id String id, String name", """
                        @Id String id,
                        @be.appify.prefab.core.annotations.operation.Autocomplete
                        @RestEndpoint(operation = be.appify.prefab.core.annotations.operation.Autocomplete.class,
                                method = "POST", path = "search") String name""");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.aggregate.Item", source));

        assertThat(compilation).succeeded();
        var controller = assertThat(compilation)
                .generatedSourceFile("test.aggregate.infrastructure.http.ItemController").contentsAsUtf8String();
        controller.contains("method = RequestMethod.POST");
        controller.contains("path = \"/search\"");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/aggregate/ItemClient.java")
                .contentsAsUtf8String().contains(".post(\"/items/search\")");
        var context = compilation.generatedFile(StandardLocation.CLASS_OUTPUT, "prefab/agent-context.md")
                .orElseThrow().getCharContent(true).toString();
        assertThat(context).contains("`POST /items/search` (autocomplete name)");
    }

    @Test
    void streamingExposesOnlySelectedMethods() {
        var source = SOURCE.replace(
                "    @Create\n", """
                            @be.appify.prefab.core.annotations.operation.Streaming(frontends = Frontend.REST)
                            public java.util.stream.Stream<String> visible() { return java.util.stream.Stream.empty(); }
                        
                            @be.appify.prefab.core.annotations.operation.Streaming
                            public java.util.stream.Stream<String> hidden() { return java.util.stream.Stream.empty(); }
                        
                            @Create
                        """);
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit")
                .compile(JavaFileObjects.forSourceString("test.aggregate.Item", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("SseEmitter visible(");
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().doesNotContain("SseEmitter hidden(");
    }

    @Test
    void multipleStreamingEndpointsUseTheirOverridesAndShareOneHeartbeatHelper() throws Exception {
        var source = SOURCE.replace(
                "    @Create\n", """
                            @be.appify.prefab.core.annotations.operation.Streaming
                            @RestEndpoint(operation = be.appify.prefab.core.annotations.operation.Streaming.class,
                                    method = "POST", path = "/first")
                            public java.util.stream.Stream<String> first() { return java.util.stream.Stream.empty(); }
                        
                            @be.appify.prefab.core.annotations.operation.Streaming
                            @RestEndpoint(operation = be.appify.prefab.core.annotations.operation.Streaming.class,
                                    path = "/second")
                            public java.util.stream.Stream<String> second() { return java.util.stream.Stream.empty(); }
                        
                            @Create
                        """);
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.aggregate.Item", source));

        assertThat(compilation).succeeded();
        var controller = compilation.generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .orElseThrow().getCharContent(false).toString();
        assertThat(controller).contains(
                "method = RequestMethod.POST", "path = \"/{id}/first\"",
                "method = RequestMethod.GET", "path = \"/{id}/second\"");
        assertThat(controller).containsOnlyOnce("void scheduleHeartbeat(");
    }

    @Test
    void pairedCreateAndUpdateGenerateOneControllerAndClient() {
        var source = """
                package test.paired;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Frontend;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Product(@Id String id, String name) {
                    @Create(frontends = Frontend.REST)
                    @CreateOrUpdate(update = "update", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    public Product {}
                    @Update(frontends = Frontend.REST)
                    @RestEndpoint(operation = Update.class, method = "PUT")
                    public Product update(String name) { return new Product(id, name); }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit")
                .compile(JavaFileObjects.forSourceString("test.paired.Product", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.paired.infrastructure.http.ProductController")
                .contentsAsUtf8String().contains("var createdId = service.create(id, request)");
        assertThat(compilation).generatedSourceFile("test.paired.infrastructure.http.ProductController")
                .contentsAsUtf8String().contains("method = RequestMethod.PUT");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/paired/ProductClient.java")
                .contentsAsUtf8String().contains("createProduct(");
    }

    @Test
    void pairedCreateAndUpdateWithDifferentSecurityCannotShareAnEndpoint() {
        var source = """
                package test.paired;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.operation.Security;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Product(@Id String id, String name) {
                    @Create(security = @Security(role = "USER"))
                    @CreateOrUpdate(update = "update", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    public Product {}
                    @Update(security = @Security(role = "ADMIN"))
                    @RestEndpoint(operation = Update.class, method = "PUT")
                    public Product update(String name) { return new Product(id, name); }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.paired.Product", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining(
                "Create and update operations sharing a REST endpoint must use the same security rule");
    }

    @Test
    void routeCollisionWithoutExplicitUpsertIsReported() {
        var source = """
                package test.paired;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Product(@Id String id, String name) {
                    @Create
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
                    public Product {}
                    @Update
                    @RestEndpoint(operation = Update.class, method = "PUT")
                    public Product update(String name) { return new Product(id, name); }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.paired.Product", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("Declare @CreateOrUpdate explicitly or assign distinct routes");
    }

    @Test
    void explicitPolicyExposesOnlySelectedOperations() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit")
                .compile(JavaFileObjects.forSourceString("test.aggregate.Item", SOURCE));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.aggregate.application.ItemService")
                .contentsAsUtf8String().contains("create(");
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().doesNotContain("create(");
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("getById(");
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("method = RequestMethod.POST");
        assertThat(compilation).generatedSourceFile("test.aggregate.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("path = \"/{id}/rename\"");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/aggregate/ItemClient.java")
                .contentsAsUtf8String().doesNotContain("createItem(");
    }

    @Test
    void polymorphicOperationsInheritRootFrontendSelection() {
        var source = POLYMORPHIC_SOURCE.formatted("frontends = Frontend.REST", "", "", "", "");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit")
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController")
                .contentsAsUtf8String().contains("service.createCircle(");
        assertThat(compilation).generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController")
                .contentsAsUtf8String().contains("service.createRectangle(");
        assertThat(compilation).generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController")
                .contentsAsUtf8String().contains("service.circleResize(");
        assertThat(compilation).generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController")
                .contentsAsUtf8String().contains("service.rectangleResize(");
    }

    @Test
    void polymorphicOperationsInheritInternalRootExposure() {
        var source = POLYMORPHIC_SOURCE.formatted("exposure = Exposure.INTERNAL", "", "", "", "")
                .replace(
                        "import be.appify.prefab.core.annotations.operation.Create;",
                        "import be.appify.prefab.core.annotations.operation.Create;\n"
                                + "import be.appify.prefab.core.annotations.operation.GetById;")
                .replace("public sealed interface Shape", "@GetById(exposure = Exposure.PUBLIC)\npublic sealed interface Shape");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.polymorphic.application.ShapeService")
                .contentsAsUtf8String().contains("createCircle(");
        assertThat(compilation).generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController")
                .contentsAsUtf8String().contains("getById(");
        assertThat(compilation).generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController")
                .contentsAsUtf8String().doesNotContain("service.createCircle(");
        assertThat(compilation).generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController")
                .contentsAsUtf8String().doesNotContain("service.circleResize(");
    }

    @Test
    void polymorphicUnexposedVariantsCannotDispatch() throws Exception {
        var source = POLYMORPHIC_SOURCE.formatted(
                "exposure = Exposure.INTERNAL",
                "exposure = Exposure.PUBLIC", "exposure = Exposure.PUBLIC", "", "");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.polymorphic.application.ShapeService")
                .contentsAsUtf8String().contains("createRectangle(");
        assertThat(compilation).generatedSourceFile("test.polymorphic.application.ShapeService")
                .contentsAsUtf8String().contains("rectangleResize(");
        var controller = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController").contentsAsUtf8String();
        controller.contains("service.createCircle(");
        controller.contains("service.circleResize(");
        controller.doesNotContain("service.createRectangle(");
        controller.doesNotContain("service.rectangleResize(");
        controller.contains("default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND)");
        var client = assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/polymorphic/ShapeClient.java")
                .contentsAsUtf8String();
        client.contains("CreateCircleRequest");
        client.doesNotContain("CreateRectangleRequest");
        client.contains("CircleResizeRequest");
        client.doesNotContain("RectangleResizeRequest");

        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var serviceType = loader.loadClass("test.polymorphic.application.ShapeService");
        var service = mock(serviceType);
        var controllerType = loader.loadClass("test.polymorphic.infrastructure.http.ShapeController");
        var constructor = controllerType.getDeclaredConstructor(serviceType);
        constructor.setAccessible(true);
        var instance = constructor.newInstance(service);
        var createUnion = loader.loadClass("test.polymorphic.infrastructure.http.CreateRequest");
        var hiddenCreate = loader.loadClass("test.polymorphic.infrastructure.http.CreateRequest$CreateRectangleRequest")
                .getConstructor(double.class).newInstance(1.0);
        var updateUnion = loader.loadClass("test.polymorphic.infrastructure.http.ResizeRequest");
        var hiddenUpdate = loader.loadClass("test.polymorphic.infrastructure.http.ResizeRequest$RectangleResizeRequest")
                .getConstructor(double.class).newInstance(1.0);
        var mapper = JsonMapper.builder().build();
        assertThat(mapper.readValue(mapper.writeValueAsString(hiddenCreate), createUnion)).isEqualTo(hiddenCreate);
        assertThat(mapper.readValue(mapper.writeValueAsString(hiddenUpdate), updateUnion)).isEqualTo(hiddenUpdate);

        assertNotFound(() -> controllerType.getMethod("create", createUnion).invoke(instance, hiddenCreate));
        assertNotFound(() -> controllerType.getMethod("resize", String.class, updateUnion)
                .invoke(instance, "id", hiddenUpdate));
        verifyNoInteractions(service);

        var publicCreateType = loader.loadClass("test.polymorphic.application.CreateShapeRequest$CreateCircleRequest");
        var publicCreate = publicCreateType.getConstructor(double.class).newInstance(2.0);
        var publicRestCreate = loader.loadClass("test.polymorphic.infrastructure.http.CreateRequest$CreateCircleRequest")
                .getConstructor(double.class).newInstance(2.0);
        var createService = serviceType.getMethod("createCircle", publicCreateType);
        when(createService.invoke(service, publicCreate)).thenReturn("new-id");
        var response = (ResponseEntity<?>) controllerType.getMethod("create", createUnion).invoke(instance, publicRestCreate);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        createService.invoke(verify(service), publicCreate);
    }

    private static void assertNotFound(ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOf(InvocationTargetException.class)
                .cause().isInstanceOfSatisfying(
                        ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void polymorphicOperationsCanSelectRestIndividually() {
        var source = POLYMORPHIC_SOURCE.formatted(
                "",
                "frontends = Frontend.REST", "frontends = Frontend.REST", "", "");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit")
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        var controller = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController").contentsAsUtf8String();
        controller.contains("service.createCircle(");
        controller.contains("service.circleResize(");
        controller.doesNotContain("service.createRectangle(");
        controller.doesNotContain("service.rectangleResize(");
        controller.contains("default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND)");
    }

    @Test
    void polymorphicUnionAcceptsAnExposedUpdateWithoutBodyFields() {
        var source = POLYMORPHIC_SOURCE.formatted(
                        "exposure = Exposure.INTERNAL",
                        "exposure = Exposure.PUBLIC", "exposure = Exposure.PUBLIC", "", "")
                .replace(
                        "public Circle resize(double size) { return new Circle(id, size); }",
                        "public Circle resize() { return this; }");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController")
                .contentsAsUtf8String().contains("service.circleResize(id)");
        var client = assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/polymorphic/ShapeClient.java")
                .contentsAsUtf8String();
        client.contains("new ResizeRequest.CircleResizeRequest()");
        client.doesNotContain("CircleResizeRequest request");
    }

    @Test
    void polymorphicUnionAcceptsAnExposedCreateWithoutBodyFields() {
        var source = POLYMORPHIC_SOURCE.formatted("", "", "", "", "")
                .replace(
                        "public Circle(double size) { this(\"circle\", size); }",
                        "public Circle() { this(\"circle\", 0); }");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController")
                .contentsAsUtf8String().contains("service.createCircle()");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/polymorphic/ShapeClient.java")
                .contentsAsUtf8String().contains("new CreateRequest.CreateCircleRequest()");
    }

    @Test
    void polymorphicNoBodyVariantsCannotShareRestRoutes() {
        var source = noBodyVariants(POLYMORPHIC_SOURCE.formatted("", "", "", "", ""));
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("Polymorphic REST create operations without a request body cannot share");
        assertThat(compilation).hadErrorContaining("Polymorphic REST update operations without a request body cannot share");
    }

    @Test
    void polymorphicNoBodyVariantsAllowOnlyOneExposedVariant() {
        var source = noBodyVariants(POLYMORPHIC_SOURCE.formatted(
                "exposure = Exposure.INTERNAL", "exposure = Exposure.PUBLIC", "exposure = Exposure.PUBLIC", "", ""));
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        var controller = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController").contentsAsUtf8String();
        controller.contains("service.createCircle()");
        controller.doesNotContain("service.createRectangle()");
    }

    @Test
    void polymorphicNoBodyVariantsCanUseSeparateRoutes() {
        var source = noBodyVariants(POLYMORPHIC_SOURCE.formatted("", "", "", "", ""))
                .replace(
                        "import be.appify.prefab.core.annotations.operation.Update;",
                        "import be.appify.prefab.core.annotations.operation.Update;\n"
                                + "import be.appify.prefab.core.annotations.rest.RestEndpoint;")
                .replace(
                        "@Create()\n        public Rectangle()",
                        "@Create()\n        @RestEndpoint(operation = Create.class, path = \"/rectangle\")\n"
                                + "        public Rectangle()")
                .replace(
                        "@Update()\n        public Rectangle resize()",
                        "@Update()\n        @RestEndpoint(operation = Update.class, path = \"/rectangle\")\n"
                                + "        public Rectangle resize()");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        var controller = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController").contentsAsUtf8String();
        controller.contains("service.createCircle()");
        controller.contains("service.createRectangle()");
    }

    @Test
    void declaredPolymorphicGroupsCanDispatchThroughDifferentRoutes() throws Exception {
        var source = splitPolymorphicRoutes(POLYMORPHIC_SOURCE.formatted("", "", "", "", ""));
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        var controller = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController").contentsAsUtf8String();
        controller.contains("createOnCircle(");
        controller.contains("createOnRectangle(");
        controller.contains("resizeOnCircle(");
        controller.contains("resizeOnRectangle(");
        controller.contains("path = \"/rectangle\"");
        controller.contains("path = \"/{id}/rectangle\"");
        var client = assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/polymorphic/ShapeClient.java")
                .contentsAsUtf8String();
        client.contains("return createOnCircle(");
        client.contains("return createOnRectangle(");
        client.contains("resizeOnCircle(id");
        client.contains("resizeOnRectangle(id");

        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var serviceType = loader.loadClass("test.polymorphic.application.ShapeService");
        var service = mock(serviceType);
        var controllerType = loader.loadClass("test.polymorphic.infrastructure.http.ShapeController");
        var constructor = controllerType.getDeclaredConstructor(serviceType);
        constructor.setAccessible(true);
        var instance = constructor.newInstance(service);
        var createUnion = loader.loadClass("test.polymorphic.infrastructure.http.CreateOnCircleRequest");
        var rectangle = loader.loadClass(
                        "test.polymorphic.infrastructure.http.CreateOnCircleRequest$CreateRectangleRequest")
                .getConstructor(double.class).newInstance(1.0);
        var updateUnion = loader.loadClass("test.polymorphic.infrastructure.http.ResizeOnCircleRequest");
        var rectangleUpdate = loader.loadClass(
                        "test.polymorphic.infrastructure.http.ResizeOnCircleRequest$RectangleResizeRequest")
                .getConstructor(double.class).newInstance(1.0);
        assertNotFound(() -> controllerType.getMethod("createOnCircle", createUnion).invoke(instance, rectangle));
        assertNotFound(() -> controllerType.getMethod("resizeOnCircle", String.class, updateUnion)
                .invoke(instance, "id", rectangleUpdate));
        verifyNoInteractions(service);
    }

    @Test
    void ungroupedPolymorphicOperationsCannotShareRestRoutes() {
        var source = POLYMORPHIC_SOURCE.formatted("", "", "", "", "")
                .replace("@RequestGroup(\"create\") ", "")
                .replace("@RequestGroup(\"resize\") ", "");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("Polymorphic REST create operations sharing an endpoint "
                + "must declare the same @RequestGroup");
        assertThat(compilation).hadErrorContaining("Polymorphic REST update operations sharing an endpoint "
                + "must declare the same @RequestGroup");
    }

    @Test
    void blankRequestGroupsAreRejected() {
        var source = POLYMORPHIC_SOURCE.formatted("", "", "", "", "")
                .replace("@RequestGroup(\"create\")", "@RequestGroup(\" \")");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("@RequestGroup name must not be blank");
    }

    @Test
    void duplicateGeneratedUnionNamesAreRejected() {
        var source = """
                package test.groups;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Exposure;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.RequestGroup;
                import be.appify.prefab.core.annotations.operation.Update;
                import org.springframework.data.annotation.Id;
                @Aggregate(exposure = Exposure.INTERNAL)
                public sealed interface Shape permits Shape.A, Shape.B, Shape.C, Shape.D {
                    record A(@Id String id, String label) implements Shape {
                        @Create @RequestGroup("first") public A(String label) { this("a", label); }
                        @Update @RequestGroup("first") public A rename(String label) { return new A(id, label); }
                    }
                    record B(@Id String id, String label) implements Shape {
                        @Create @RequestGroup("first") public B(String label) { this("b", label); }
                        @Update @RequestGroup("first") public B rename(String label) { return new B(id, label); }
                    }
                    record C(@Id String id, String label) implements Shape {
                        @Create @RequestGroup("second") public C(String label) { this("c", label); }
                        @Update @RequestGroup("second") public C rename(String label) { return new C(id, label); }
                    }
                    record D(@Id String id, String label) implements Shape {
                        @Create @RequestGroup("second") public D(String label) { this("d", label); }
                        @Update @RequestGroup("second") public D rename(String label) { return new D(id, label); }
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.groups.Shape", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("only one create request union");
        assertThat(compilation).hadErrorContaining("only one request union for update 'rename'");
    }

    @Test
    void changingRestRoutesDoesNotChangeDeclaredSharedRequestTypes() throws Exception {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.removeIf(plugin -> plugin instanceof FrontendPlugin frontend && frontend.id().equals(Frontend.REST));
        var source = POLYMORPHIC_SOURCE.formatted("", "", "", "", "");
        var original = javac().withProcessors(new PrefabProcessor(plugins))
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));
        var changed = javac().withProcessors(new PrefabProcessor(plugins))
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", splitPolymorphicRoutes(source)));

        assertThat(original).succeeded();
        assertThat(changed).succeeded();
        for (var type : List.of("ShapeService", "CreateShapeRequest", "ShapeResizeRequest")) {
            var name = "test.polymorphic.application." + type;
            assertThat(changed.generatedSourceFile(name).orElseThrow().getCharContent(false).toString())
                    .isEqualTo(original.generatedSourceFile(name).orElseThrow().getCharContent(false).toString());
        }
    }

    @Test
    void updateGroupRemainsAUnionWhenParametersBecomeRouteKeysWithoutRest() {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.removeIf(plugin -> plugin instanceof FrontendPlugin frontend && frontend.id().equals(Frontend.REST));
        var source = POLYMORPHIC_SOURCE.formatted("", "", "", "", "").replace("double size", "String size")
                .replace(
                        "@Update()", """
                                @Update()
                                @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = Update.class, path = "/{size}")
                                """);
        var compilation = javac().withProcessors(new PrefabProcessor(plugins))
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.polymorphic.application.ShapeResizeRequest")
                .contentsAsUtf8String().contains("sealed interface ShapeResizeRequest");
        var service = assertThat(compilation).generatedSourceFile("test.polymorphic.application.ShapeService")
                .contentsAsUtf8String();
        service.contains("circleResize(String id, @Valid CircleResizeRequest request)");
        service.contains("rectangleResize(String id, @Valid RectangleResizeRequest request)");
    }

    @Test
    void polymorphicCreateAndUpdateRouteKeysStayOutOfRequestBodies() {
        var source = POLYMORPHIC_SOURCE.formatted("", "", "", "", "").replace("double size", "String size")
                .replace(
                        "import be.appify.prefab.core.annotations.operation.Update;",
                        "import be.appify.prefab.core.annotations.operation.Update;\n"
                                + "import be.appify.prefab.core.annotations.rest.RestEndpoint;")
                .replace(
                        "@Create()", """
                                @Create()
                                @RestEndpoint(operation = Create.class, path = "/{size}")
                                """)
                .replace(
                        "@Update()", """
                                @Update()
                                @RestEndpoint(operation = Update.class, path = "/{size}")
                                """);
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();

        var controller = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController").contentsAsUtf8String();
        controller.contains("service.createCircle(new CreateShapeRequest.CreateCircleRequest(size))");
        controller.contains("service.rectangleResize(id, new RectangleResizeRequest(size))");

        var createRequest = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.infrastructure.http.CreateRequest").contentsAsUtf8String();
        createRequest.contains("record CreateCircleRequest()");
        createRequest.doesNotContain("String size");
        var updateRequest = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.infrastructure.http.ResizeRequest").contentsAsUtf8String();
        updateRequest.contains("record CircleResizeRequest()");
        updateRequest.doesNotContain("String size");

        var client = assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/polymorphic/ShapeClient.java")
                .contentsAsUtf8String();
        client.contains("\"/shapes/{size}\", size");
        client.contains("\"/shapes/{id}/{size}\", id, size");
    }

    @Test
    void ungroupedPolymorphicUpdatesBindRouteKeysWithAndWithoutBody() throws Exception {
        var source = POLYMORPHIC_SOURCE.formatted("", "", "", "", "")
                .replace("@RequestGroup(\"resize\") ", "")
                .replace(
                        "import be.appify.prefab.core.annotations.operation.Update;",
                        "import be.appify.prefab.core.annotations.operation.Update;\n"
                                + "import be.appify.prefab.core.annotations.rest.RestEndpoint;")
                .replace(
                        "@Update()\n        public Circle resize(double size)",
                        "@Update()\n        @RestEndpoint(operation = Update.class, path = \"/circle/{region}/{zone}\")\n"
                                + "        public Circle resize(@be.appify.prefab.core.annotations.operation.ServiceKey String zone, "
                                + "@be.appify.prefab.core.annotations.operation.ServiceKey String region, double size)")
                .replace(
                        "@Update()\n        public Rectangle resize(double size) { return new Rectangle(id, size); }",
                        "@Update()\n        @RestEndpoint(operation = Update.class, path = \"/rectangle/{zone}/{unused}\")\n"
                                + "        public Rectangle resize(@be.appify.prefab.core.annotations.operation.ServiceKey String zone) { return this; }");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        var controller = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController").contentsAsUtf8String();
        controller.contains("service.circleResize(id, zone, region, request)");
        controller.contains("service.rectangleResize(id, zone)");
        var request = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.application.CircleResizeRequest").contentsAsUtf8String();
        request.doesNotContain("String zone");
        request.doesNotContain("String region");
        var client = assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/polymorphic/ShapeClient.java")
                .contentsAsUtf8String();
        client.contains("\"/shapes/{id}/circle/{region}/{zone}\", id, region, zone");
        client.contains("\"/shapes/{id}/rectangle/{zone}/{unused}\", id, zone, unused");
        client.contains("circleResize(id, region, zone, new CircleResizeRequest(size))");
        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var serviceType = loader.loadClass("test.polymorphic.application.ShapeService");
        var service = mock(serviceType, invocation -> Optional.empty());
        var controllerType = loader.loadClass("test.polymorphic.infrastructure.http.ShapeController");
        var controllerConstructor = controllerType.getDeclaredConstructor(serviceType);
        controllerConstructor.setAccessible(true);
        var instance = controllerConstructor.newInstance(service);
        var requestType = loader.loadClass("test.polymorphic.application.CircleResizeRequest");
        var body = requestType.getConstructor(double.class).newInstance(2.0);
        controllerType.getMethod("circleResize", String.class, String.class, String.class, requestType)
                .invoke(instance, "id", "region", "zone", body);
        serviceType.getMethod("circleResize", String.class, String.class, String.class, requestType)
                .invoke(verify(service), "id", "zone", "region", body);
        controllerType.getMethod("rectangleResize", String.class, String.class, String.class)
                .invoke(instance, "id", "zone", "unused");
        serviceType.getMethod("rectangleResize", String.class, String.class)
                .invoke(verify(service), "id", "zone");
        assertPolymorphicClientCompiles(compilation, source);
    }

    @Test
    void restRoutesRejectUnboundNonStringAndReservedPlaceholders() {
        var unbound = """
                package test.path;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate public record Item(@Id String id, String name) {
                    @Create
                    @RestEndpoint(operation = Create.class, path = "/{unknown}")
                    public Item(String name) { this("id", name); }
                    @Update
                    @RestEndpoint(operation = Update.class, path = "/{id}")
                    public Item rename(String name) { return new Item(id, name); }
                }
                """;
        var unboundCompilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.path.Item", unbound));

        assertThat(unboundCompilation).failed();
        assertThat(unboundCompilation).hadErrorContaining(
                "REST @Create route placeholder '{unknown}' must match an operation parameter typed String.");
        assertThat(unboundCompilation).hadErrorContaining(
                "REST @Update route placeholder '{id}' conflicts with a path variable already supplied by Prefab.");

        var nonString = """
                package test.path;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate public record Item(@Id String id, String name) {
                    @Create
                    @RestEndpoint(operation = Create.class, path = "/{region}")
                    public Item(Integer region) { this("id", region.toString()); }
                }
                """;
        var nonStringCompilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.path.Item", nonString));

        assertThat(nonStringCompilation).failed();
        assertThat(nonStringCompilation).hadErrorContaining(
                "REST @Create route placeholder '{region}' must match a parameter typed String, but found Integer.");

        var parentCollision = """
                package test.path;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Parent;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import be.appify.prefab.core.service.Reference;
                import org.springframework.data.annotation.Id;
                @Aggregate public record Project(@Id String id) {}
                @Aggregate record Task(@Id String id, @Parent Reference<Project> project) {
                    @Create
                    @RestEndpoint(operation = Create.class, path = "/{projectId}")
                    public Task(Reference<Project> project) { this("id", project); }
                }
                """;
        var parentCollisionCompilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.path.Project", parentCollision));

        assertThat(parentCollisionCompilation).failed();
        assertThat(parentCollisionCompilation).hadErrorContaining(
                "REST @Create route placeholder '{projectId}' conflicts with a path variable already supplied by Prefab.");
    }

    @Test
    void upsertRoutesRejectNonStringPathParameters() {
        var source = """
                package test.path;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate public record Item(@Id String id, String region) {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}/{region}")
                    public Item(String id, Integer region) { this(id, region.toString()); }
                    @Update
                    @RestEndpoint(operation = Update.class, method = "PUT", path = "/{region}")
                    public Item rename(Integer region) { return new Item(id, region.toString()); }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.path.Item", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining(
                "REST @CreateOrUpdate route placeholder '{region}' must match a parameter typed String or a single-String value type, but found Integer.");
    }

    @Test
    void upsertRoutesAcceptSingleStringValuePathParameters() {
        var source = """
                package test.path;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate public record Item(@Id String id, Region region, String name) {
                    @Create
                    @CreateOrUpdate(update = "rename", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}/{region}")
                    public Item {}
                    @Update
                    @RestEndpoint(operation = Update.class, method = "PUT", path = "/{region}")
                    public Item rename(Region region, String name) { return new Item(id, region, name); }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(
                        JavaFileObjects.forSourceString("test.path.Region", """
                                package test.path;
                                public record Region(String value) {}
                                """),
                        JavaFileObjects.forSourceString("test.path.Item", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.path.infrastructure.http.ItemController")
                .contentsAsUtf8String().contains("String region");
    }

    private static void assertPolymorphicClientCompiles(Compilation compilation, String source) throws Exception {
        var clientSource = compilation.generatedFile(StandardLocation.CLASS_OUTPUT, "test/polymorphic/ShapeClient.java")
                .orElseThrow().getCharContent(false).toString();
        var clientCompilation = javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("test.polymorphic.Shape", source),
                JavaFileObjects.forSourceString("test.polymorphic.ShapeClient", clientSource),
                JavaFileObjects.forSourceString(
                        "be.appify.prefab.test.TestUtil", """
                                package be.appify.prefab.test;
                                import org.springframework.test.web.servlet.ResultActions;
                                public class TestUtil {
                                    public static String idOf(ResultActions result) { return ""; }
                                }
                                """),
                JavaFileObjects.forSourceString(
                        "org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors", """
                                package org.springframework.security.test.web.servlet.request;
                                import org.springframework.test.web.servlet.request.RequestPostProcessor;
                                public class SecurityMockMvcRequestPostProcessors {
                                    public static RequestPostProcessor user(String username) { return request -> request; }
                                }
                                """));
        assertThat(clientCompilation).succeeded();
    }

    @Test
    void ungroupedPolymorphicCreatesBindRouteKeysWithAndWithoutBody() throws Exception {
        var source = POLYMORPHIC_SOURCE.formatted("", "", "", "", "")
                .replace("@RequestGroup(\"create\") ", "")
                .replace(
                        "import be.appify.prefab.core.annotations.operation.Update;",
                        "import be.appify.prefab.core.annotations.operation.Update;\n"
                                + "import be.appify.prefab.core.annotations.rest.RestEndpoint;")
                .replace(
                        "@Create()\n        public Circle(double size)",
                        "@Create()\n        @RestEndpoint(operation = Create.class, path = \"/circle/{region}/{zone}\")\n"
                                + "        public Circle(@be.appify.prefab.core.annotations.operation.ServiceKey String zone, "
                                + "@be.appify.prefab.core.annotations.operation.ServiceKey String region, double size)")
                .replace(
                        "@Create()\n        public Rectangle(double size) { this(\"rectangle\", size); }",
                        "@Create()\n        @RestEndpoint(operation = Create.class, path = \"/rectangle/{zone}/{unused}\")\n"
                                + "        public Rectangle(@be.appify.prefab.core.annotations.operation.ServiceKey String zone) { this(\"rectangle\", 0); }");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        var request = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.application.CreateCircleRequest").contentsAsUtf8String();
        request.doesNotContain("String zone");
        request.doesNotContain("String region");
        var controller = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController").contentsAsUtf8String();
        controller.contains("service.createCircle(zone, region, request)");
        controller.contains("service.createRectangle(zone)");
        var client = assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/polymorphic/ShapeClient.java")
                .contentsAsUtf8String();
        client.contains("\"/shapes/circle/{region}/{zone}\", region, zone");
        client.contains("\"/shapes/rectangle/{zone}/{unused}\", zone, unused");
        client.contains("new CreateCircleRequest(size)");

        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var serviceType = loader.loadClass("test.polymorphic.application.ShapeService");
        var service = mock(serviceType, invocation -> "new-id");
        var controllerType = loader.loadClass("test.polymorphic.infrastructure.http.ShapeController");
        var controllerConstructor = controllerType.getDeclaredConstructor(serviceType);
        controllerConstructor.setAccessible(true);
        var instance = controllerConstructor.newInstance(service);
        var requestType = loader.loadClass("test.polymorphic.application.CreateCircleRequest");
        var body = requestType.getConstructor(double.class).newInstance(2.0);
        controllerType.getMethod("createCircle", String.class, String.class, requestType)
                .invoke(instance, "zone", "region", body);
        serviceType.getMethod("createCircle", String.class, String.class, requestType)
                .invoke(verify(service), "zone", "region", body);
        controllerType.getMethod("createRectangle", String.class).invoke(instance, "zone");
        serviceType.getMethod("createRectangle", String.class).invoke(verify(service), "zone");
        assertPolymorphicClientCompiles(compilation, source);

        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.removeIf(plugin -> plugin instanceof FrontendPlugin frontend && frontend.id().equals(Frontend.REST));
        var withoutRest = javac().withProcessors(new PrefabProcessor(plugins))
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));
        assertThat(withoutRest).succeeded();
        assertThat(withoutRest).generatedSourceFile("test.polymorphic.application.ShapeService")
                .contentsAsUtf8String().contains("createCircle(String zone, String region,");
        assertThat(withoutRest).generatedSourceFile("test.polymorphic.application.CreateCircleRequest")
                .contentsAsUtf8String().doesNotContain("String zone");
    }

    private static String splitPolymorphicRoutes(String source) {
        return source.replace(
                        "import be.appify.prefab.core.annotations.operation.Update;",
                        "import be.appify.prefab.core.annotations.operation.Update;\n"
                                + "import be.appify.prefab.core.annotations.rest.RestEndpoint;")
                .replace(
                        "@Create()\n        public Rectangle(double size)",
                        "@Create()\n        @RestEndpoint(operation = Create.class, path = \"/rectangle\")\n"
                                + "        public Rectangle(double size)")
                .replace(
                        "@Update()\n        public Rectangle resize(double size)",
                        "@Update()\n        @RestEndpoint(operation = Update.class, path = \"/rectangle\")\n"
                                + "        public Rectangle resize(double size)");
    }

    @Test
    void polymorphicNoBodyVariantsDoNotRequireRestRoutesWithoutRest() {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.removeIf(plugin -> plugin instanceof FrontendPlugin frontend && frontend.id().equals(Frontend.REST));
        var source = noBodyVariants(POLYMORPHIC_SOURCE.formatted("", "", "", "", ""));
        var compilation = javac().withProcessors(new PrefabProcessor(plugins))
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        var service = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.application.ShapeService").contentsAsUtf8String();
        service.contains("createCircle(");
        service.contains("createRectangle(");
    }

    @Test
    void polymorphicUpdatesWithDifferentNamesCannotShareARoute() {
        var source = POLYMORPHIC_SOURCE.formatted("", "", "", "", "")
                .replace("public Rectangle resize(double size)", "public Rectangle reshape(double size)");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("Polymorphic REST update operations with different names cannot share");
    }

    @Test
    void polymorphicUpdatesWithDifferentNamesCanShareARouteWhenOneIsHidden() {
        var source = POLYMORPHIC_SOURCE.formatted("", "", "", "", "exposure = Exposure.INTERNAL")
                .replace("public Rectangle resize(double size)", "public Rectangle reshape(double size)");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        var controller = assertThat(compilation)
                .generatedSourceFile("test.polymorphic.infrastructure.http.ShapeController").contentsAsUtf8String();
        controller.contains("service.circleResize(");
        controller.doesNotContain("service.rectangleReshape(");
    }

    private static String noBodyVariants(String source) {
        return source
                .replace(
                        "public Circle(double size) { this(\"circle\", size); }",
                        "public Circle() { this(\"circle\", 0); }")
                .replace(
                        "public Rectangle(double size) { this(\"rectangle\", size); }",
                        "public Rectangle() { this(\"rectangle\", 0); }")
                .replace(
                        "public Circle resize(double size) { return new Circle(id, size); }",
                        "public Circle resize() { return this; }")
                .replace(
                        "public Rectangle resize(double size) { return new Rectangle(id, size); }",
                        "public Rectangle resize() { return this; }");
    }

    @Test
    void polymorphicUnionRejectsConflictingExposedSecurityRules() {
        var source = POLYMORPHIC_SOURCE.formatted(
                "", "security = @Security(publicAccess = true)",
                "security = @Security(publicAccess = true)", "", "");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("Polymorphic REST operations sharing an endpoint must use the same security rule");
    }

    @Test
    void polymorphicUnionIgnoresUnexposedSecurityRules() {
        var source = POLYMORPHIC_SOURCE.formatted(
                "exposure = Exposure.INTERNAL",
                "exposure = Exposure.PUBLIC", "exposure = Exposure.PUBLIC",
                "security = @Security(publicAccess = true)", "security = @Security(publicAccess = true)");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
    }

    @Test
    void conflictingRestSecurityDoesNotPreventSharedServiceGenerationWithoutRest() {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.removeIf(plugin -> plugin instanceof FrontendPlugin frontend && frontend.id().equals(Frontend.REST));
        var source = POLYMORPHIC_SOURCE.formatted(
                "", "security = @Security(publicAccess = true)",
                "security = @Security(publicAccess = true)", "", "");
        var compilation = javac().withProcessors(new PrefabProcessor(plugins))
                .compile(JavaFileObjects.forSourceString("test.polymorphic.Shape", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.polymorphic.application.ShapeService")
                .contentsAsUtf8String().contains("createCircle(");
    }
}
