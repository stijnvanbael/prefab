package be.appify.prefab.processor;

import be.appify.prefab.core.domain.BinaryUpload;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javax.tools.StandardLocation;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class RestServiceKeyIntegrationTest {
    @Test
    void createBindsAServiceKeyFromTheBodyAndARequestFieldFromTheRoute() throws Exception {
        var source = """
                package test.keys;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.ServiceKey;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Parcel(@Id String id, String zone, String label, long version) {
                    @Create
                    @RestEndpoint(operation = Create.class, path = "/{zone}")
                    public Parcel(@ServiceKey String tenant, String zone, String label) {
                        this(tenant, zone, label, 0L);
                    }
                    @Update
                    @RestEndpoint(operation = Update.class, path = "/{zone}")
                    public Parcel rename(@ServiceKey String tenant, String zone, String label) {
                        return new Parcel(tenant, zone, label);
                    }

                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.keys.Parcel", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.keys.application.CreateParcelRequest")
                .contentsAsUtf8String().contains("String zone");
        assertThat(compilation).generatedSourceFile("test.keys.application.CreateParcelRequest")
                .contentsAsUtf8String().contains("String label");
        assertThat(compilation).generatedSourceFile("test.keys.application.CreateParcelRequest")
                .contentsAsUtf8String().doesNotContain("String tenant");
        assertThat(compilation).generatedSourceFile("test.keys.infrastructure.http.CreateParcelHttpRequest")
                .contentsAsUtf8String().contains("String tenant");
        assertThat(compilation).generatedSourceFile("test.keys.infrastructure.http.CreateParcelHttpRequest")
                .contentsAsUtf8String().contains("String label");
        assertThat(compilation).generatedSourceFile("test.keys.infrastructure.http.CreateParcelHttpRequest")
                .contentsAsUtf8String().doesNotContain("String zone");
        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var serviceType = loader.loadClass("test.keys.application.ParcelService");
        var bodyType = loader.loadClass("test.keys.infrastructure.http.CreateParcelHttpRequest");
        var controllerType = loader.loadClass("test.keys.infrastructure.http.ParcelController");
        var captured = new AtomicReference<Object[]>();
        var service = mock(serviceType, invocation -> {
            captured.set(invocation.getArguments());
            return invocation.getMethod().getName().equals("create") ? "created" : Optional.empty();
        });
        var constructor = controllerType.getDeclaredConstructor(serviceType);
        constructor.setAccessible(true);
        var controller = constructor.newInstance(service);
        var body = bodyType.getConstructor(String.class, String.class).newInstance("tenant-a", "label-a");

        var create = controllerType.getDeclaredMethod("create", String.class, bodyType);
        create.setAccessible(true);
        create.invoke(controller, "zone-a", body);

        assertThat(captured.get()[0]).isEqualTo("tenant-a");
        assertThat(captured.get()[1].getClass().getMethod("zone").invoke(captured.get()[1])).isEqualTo("zone-a");
        assertThat(captured.get()[1].getClass().getMethod("label").invoke(captured.get()[1])).isEqualTo("label-a");

        var updateBodyType = loader.loadClass("test.keys.infrastructure.http.ParcelRenameHttpRequest");
        var updateBody = updateBodyType.getConstructor(String.class, String.class).newInstance("tenant-b", "label-b");
        var rename = controllerType.getDeclaredMethod("rename", String.class, String.class, updateBodyType);
        rename.setAccessible(true);
        rename.invoke(controller, "parcel-id", "zone-b", updateBody);

        assertThat(captured.get()[0]).isEqualTo("parcel-id");
        assertThat(captured.get()[1]).isEqualTo("tenant-b");
        assertThat(captured.get()[2].getClass().getMethod("zone").invoke(captured.get()[2])).isEqualTo("zone-b");
        assertThat(captured.get()[2].getClass().getMethod("label").invoke(captured.get()[2])).isEqualTo("label-b");
        assertClientCompiles(compilation, source, "test.keys.Parcel");
    }

    @Test
    void polymorphicDispatchReconstructsSharedRequestsAndSuppliesBodyKeys() throws Exception {
        var source = """
                package test.shapes;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public sealed interface Shape permits Shape.Circle, Shape.Square {
                    record Circle(@Id String id, String zone, String label, long version) implements Shape {
                        @Create @RequestGroup("create")
                        @RestEndpoint(operation = Create.class, path = "/{zone}")
                        public Circle(@ServiceKey String tenant, String zone, String label) {
                            this(tenant, zone, label, 0L);
                        }
                        @Update @RequestGroup("rename")
                        @RestEndpoint(operation = Update.class, path = "/{zone}")
                        public Circle rename(@ServiceKey String tenant, String zone, String label) {
                            return new Circle(tenant, zone, label);
                        }
                    }
                    record Square(@Id String id, String zone, String label, long version) implements Shape {
                        @Create @RequestGroup("create")
                        @RestEndpoint(operation = Create.class, path = "/{zone}")
                        public Square(@ServiceKey String tenant, String zone, String label) {
                            this(tenant, zone, label, 0L);
                        }
                        @Update @RequestGroup("rename")
                        @RestEndpoint(operation = Update.class, path = "/{zone}")
                        public Square rename(@ServiceKey String tenant, String zone, String label) {
                            return new Square(tenant, zone, label);
                        }
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.shapes.Shape", source));

        assertThat(compilation).succeeded();
        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var serviceType = loader.loadClass("test.shapes.application.ShapeService");
        var controllerType = loader.loadClass("test.shapes.infrastructure.http.ShapeController");
        var captured = new AtomicReference<Object[]>();
        var service = mock(serviceType, invocation -> {
            captured.set(invocation.getArguments());
            return invocation.getMethod().getName().startsWith("create") ? "created" : Optional.empty();
        });
        var constructor = controllerType.getDeclaredConstructor(serviceType);
        constructor.setAccessible(true);
        var controller = constructor.newInstance(service);
        var createUnion = loader.loadClass("test.shapes.infrastructure.http.CreateRequest");
        var createBodyType = loader.loadClass("test.shapes.infrastructure.http.CreateRequest$CreateCircleRequest");
        var createBody = createBodyType.getConstructor(String.class, String.class).newInstance("tenant-a", "label-a");
        controllerType.getMethod("create", String.class, createUnion).invoke(controller, "zone-a", createBody);
        assertThat(captured.get()[0]).isEqualTo("tenant-a");
        assertThat(captured.get()[1].getClass().getMethod("zone").invoke(captured.get()[1])).isEqualTo("zone-a");

        var updateUnion = loader.loadClass("test.shapes.infrastructure.http.RenameRequest");
        var updateBodyType = loader.loadClass("test.shapes.infrastructure.http.RenameRequest$SquareRenameRequest");
        var updateBody = updateBodyType.getConstructor(String.class, String.class).newInstance("tenant-b", "label-b");
        controllerType.getMethod("rename", String.class, String.class, updateUnion)
                .invoke(controller, "shape-id", "zone-b", updateBody);
        assertThat(captured.get()[0]).isEqualTo("shape-id");
        assertThat(captured.get()[1]).isEqualTo("tenant-b");
        assertThat(captured.get()[2].getClass().getMethod("zone").invoke(captured.get()[2])).isEqualTo("zone-b");
        assertClientCompiles(compilation, source, "test.shapes.Shape");
    }

    @Test
    void ungroupedPolymorphicRoutesReconstructBodylessSharedRequests() throws Exception {
        var source = """
                package test.pathonly;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate public sealed interface Shape permits Shape.Circle, Shape.Square {
                    record Circle(@Id String id, String zone, long version) implements Shape {
                        @Create @RestEndpoint(operation = Create.class, path = "/circle/{zone}/{tenant}")
                        public Circle(@ServiceKey String tenant, String zone) { this(tenant, zone, 0L); }
                        @Update @RestEndpoint(operation = Update.class, path = "/circle/{zone}/{tenant}")
                        public Circle move(@ServiceKey String tenant, String zone) { return new Circle(tenant, zone); }
                    }
                    record Square(@Id String id, String zone) implements Shape {}
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.pathonly.Shape", source));

        assertThat(compilation).succeeded();
        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var serviceType = loader.loadClass("test.pathonly.application.ShapeService");
        var controllerType = loader.loadClass("test.pathonly.infrastructure.http.ShapeController");
        var captured = new AtomicReference<Object[]>();
        var service = mock(serviceType, invocation -> {
            captured.set(invocation.getArguments());
            return invocation.getMethod().getName().startsWith("create") ? "created" : Optional.empty();
        });
        var constructor = controllerType.getDeclaredConstructor(serviceType);
        constructor.setAccessible(true);
        var controller = constructor.newInstance(service);
        controllerType.getMethod("createCircle", String.class, String.class)
                .invoke(controller, "tenant-a", "zone-a");
        assertThat(captured.get()[0]).isEqualTo("tenant-a");
        assertThat(captured.get()[1].getClass().getMethod("zone").invoke(captured.get()[1])).isEqualTo("zone-a");
        controllerType.getMethod("circleMove", String.class, String.class, String.class)
                .invoke(controller, "shape-id", "zone-b", "tenant-b");
        assertThat(captured.get()[0]).isEqualTo("shape-id");
        assertThat(captured.get()[1]).isEqualTo("tenant-b");
        assertThat(captured.get()[2].getClass().getMethod("zone").invoke(captured.get()[2])).isEqualTo("zone-b");
        assertClientCompiles(compilation, source, "test.pathonly.Shape");
    }

    @Test
    void upsertAcceptsBodyLookupAndKeyDeclaredOnTheUpdate() throws Exception {
        var source = """
                package test.upsert;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Parcel(@Id String id, String zone, String label, String tenant, long version) {
                    @Create @CreateOrUpdate(update = "rename", lookupKey = "id")
                    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{zone}")
                    public Parcel(String id, String zone, String label, String tenant) {
                        this(id, zone, label, tenant, 0L);
                    }
                    @Update
                    @RestEndpoint(operation = Update.class, method = "PUT", path = "/{zone}")
                    public Parcel rename(String zone, String label, @ServiceKey String tenant) {
                        return new Parcel(id, zone, label, tenant);
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.upsert.Parcel", source));

        assertThat(compilation).succeeded();
        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var serviceType = loader.loadClass("test.upsert.application.ParcelService");
        var controllerType = loader.loadClass("test.upsert.infrastructure.http.ParcelController");
        var bodyType = loader.loadClass("test.upsert.infrastructure.http.CreateParcelHttpRequest");
        var captured = new AtomicReference<Object[]>();
        var service = mock(serviceType, invocation -> {
            captured.set(invocation.getArguments());
            return "created";
        });
        var constructor = controllerType.getDeclaredConstructor(serviceType);
        constructor.setAccessible(true);
        var controller = constructor.newInstance(service);
        var body = bodyType.getConstructor(String.class, String.class, String.class)
                .newInstance("parcel-id", "label-a", "tenant-a");
        controllerType.getMethod("create", String.class, bodyType).invoke(controller, "zone-a", body);

        assertThat(captured.get()[0]).isEqualTo("parcel-id");
        assertThat(captured.get()[1]).isEqualTo("tenant-a");
        assertThat(captured.get()[2].getClass().getMethod("zone").invoke(captured.get()[2])).isEqualTo("zone-a");
        assertThat(captured.get()[2].getClass().getMethod("label").invoke(captured.get()[2])).isEqualTo("label-a");
        assertClientCompiles(compilation, source, "test.upsert.Parcel");
    }

    @Test
    void upsertBindsWrappedLookupAndUpdateOnlyKeyFromBody() throws Exception {
        var source = """
                package test.wrapped;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate public record Item(@Id String id, Region region, String label) {
                    public record Key(String value) {}
                    public record Region(String value) {}
                    @Create @CreateOrUpdate(update = "rename", lookupKey = "key")
                    @RestEndpoint(operation = Create.class, method = "PUT")
                    public Item(Key key, String label) { this(key.value(), null, label); }
                    @Update
                    public Item rename(@ServiceKey Region region, String label) {
                        return new Item(id, region, label);
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.wrapped.Item", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.wrapped.application.ItemService")
                .contentsAsUtf8String().contains("aggregate.rename(new Item.Region(region), request.label())");
        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var serviceType = loader.loadClass("test.wrapped.application.ItemService");
        var controllerType = loader.loadClass("test.wrapped.infrastructure.http.ItemController");
        var bodyType = loader.loadClass("test.wrapped.infrastructure.http.CreateItemHttpRequest");
        var captured = new AtomicReference<Object[]>();
        var service = mock(serviceType, invocation -> {
            captured.set(invocation.getArguments());
            return "created";
        });
        var constructor = controllerType.getDeclaredConstructor(serviceType);
        constructor.setAccessible(true);
        var controller = constructor.newInstance(service);
        var body = bodyType.getConstructor(String.class, String.class, String.class)
                .newInstance("key-a", "label-a", "region-a");
        controllerType.getMethod("create", bodyType).invoke(controller, body);
        assertThat(captured.get()[0]).isEqualTo("key-a");
        assertThat(captured.get()[1]).isEqualTo("region-a");
        assertThat(captured.get()[2].getClass().getMethod("label").invoke(captured.get()[2])).isEqualTo("label-a");
        assertClientCompiles(compilation, source, "test.wrapped.Item");
    }

    @Test
    void asyncCreateAdaptsMultipartBodyAndBodylessRoutes() throws Exception {
        var source = """
                package test.async;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.AsyncCommit;
                import be.appify.prefab.core.annotations.Generate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.ServiceKey;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import be.appify.prefab.core.domain.Binary;
                import be.appify.prefab.processor.assertion.AssertionPlugin;
                import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
                import be.appify.prefab.processor.mother.MotherPlugin;
                import org.springframework.data.annotation.Id;
                @Aggregate @AsyncCommit
                @Generate(plugin = MotherPlugin.class, enabled = false)
                @Generate(plugin = AssertionPlugin.class, enabled = false)
                @Generate(plugin = DbMigrationPlugin.class, enabled = false)
                public record Document(@Id String id, String zone, String title, Binary file) {
                    @Create @RestEndpoint(operation = Create.class, path = "/upload/{zone}")
                    public static void upload(@ServiceKey String tenant, String zone, String title, Binary file) {}
                    @Create @RestEndpoint(operation = Create.class, path = "/empty/{last}/{first}")
                    public static void empty(@ServiceKey String first, @ServiceKey String last) {}
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.async.Document", source));

        assertThat(compilation).succeeded();
        var loader = new GeneratedClasses(compilation, getClass().getClassLoader());
        var serviceType = loader.loadClass("test.async.application.DocumentService");
        var controllerType = loader.loadClass("test.async.infrastructure.http.DocumentController");
        var bodyType = loader.loadClass("test.async.infrastructure.http.UploadHttpRequest");
        var captured = new AtomicReference<Object[]>();
        var service = mock(serviceType, invocation -> {
            captured.set(invocation.getArguments());
            return null;
        });
        var constructor = controllerType.getDeclaredConstructor(serviceType);
        constructor.setAccessible(true);
        var controller = constructor.newInstance(service);
        var body = bodyType.getConstructors()[0].newInstance("tenant-a", "title-a", null);
        var file = new MockMultipartFile("file", "file.txt", "text/plain", new byte[] {1, 2});
        controllerType.getMethod("upload", String.class, bodyType, MultipartFile.class)
                .invoke(controller, "zone-a", body, file);
        assertThat(captured.get()[0]).isEqualTo("tenant-a");
        assertThat(captured.get()[1].getClass().getMethod("zone").invoke(captured.get()[1])).isEqualTo("zone-a");
        var upload = captured.get()[1].getClass().getMethod("file").invoke(captured.get()[1]);
        assertThat(upload).isNotNull();
        assertThat(((BinaryUpload) upload).name()).isEqualTo("file.txt");
        controllerType.getMethod("empty", String.class, String.class).invoke(controller, "first-a", "last-a");
        assertThat(captured.get()).containsExactly("first-a", "last-a");
        var client = compilation.generatedFile(StandardLocation.CLASS_OUTPUT, "test/async/DocumentClient.java")
                .orElseThrow().getCharContent(false).toString();
        assertThat(client).contains(".multipart(HttpMethod.valueOf(\"POST\"), \"/documents/upload/{zone}\", zone)");
        assertThat(client).contains("\"/documents/empty/{last}/{first}\", last, first");
        var clientCompilation = assertClientCompiles(compilation, source, "test.async.Document");
        var clientLoader = new GeneratedClasses(clientCompilation, getClass().getClassLoader());
        var clientServiceType = clientLoader.loadClass("test.async.application.DocumentService");
        var clientControllerType = clientLoader.loadClass("test.async.infrastructure.http.DocumentController");
        var clientService = mock(clientServiceType, invocation -> {
            captured.set(invocation.getArguments());
            return null;
        });
        var clientControllerConstructor = clientControllerType.getDeclaredConstructor(clientServiceType);
        clientControllerConstructor.setAccessible(true);
        var clientController = clientControllerConstructor.newInstance(clientService);
        var mockMvc = MockMvcBuilders.standaloneSetup(clientController).build();
        var clientType = clientLoader.loadClass("test.async.DocumentClient");
        var clientConstructor = clientType.getDeclaredConstructor(MockMvc.class, JsonMapper.class, List.class);
        clientConstructor.setAccessible(true);
        var generatedClient = clientConstructor.newInstance(mockMvc, new JsonMapper(), List.of());
        clientType.getMethod("upload", String.class, String.class, String.class, MultipartFile.class)
                .invoke(generatedClient, "zone-b", "tenant-b", "title-b", file);
        assertThat(captured.get()[0]).isEqualTo("tenant-b");
        assertThat(captured.get()[1].getClass().getMethod("zone").invoke(captured.get()[1])).isEqualTo("zone-b");
        assertThat(captured.get()[1].getClass().getMethod("title").invoke(captured.get()[1])).isEqualTo("title-b");
        var clientUpload = (BinaryUpload) captured.get()[1].getClass().getMethod("file").invoke(captured.get()[1]);
        assertThat(clientUpload.name()).isEqualTo("file.txt");
        try (var content = clientUpload.content()) {
            assertThat(content.readAllBytes()).containsExactly(1, 2);
        }
    }

    private static Compilation assertClientCompiles(Compilation compilation, String source, String aggregate) throws Exception {
        var client = aggregate + "Client";
        var clientPath = client.replace('.', '/') + ".java";
        var clientSource = compilation.generatedFile(StandardLocation.CLASS_OUTPUT, clientPath)
                .orElseThrow().getCharContent(false).toString();
        var result = javac().withOptions("-parameters").withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString(aggregate, source),
                JavaFileObjects.forSourceString(client, clientSource),
                JavaFileObjects.forSourceString("be.appify.prefab.test.TestUtil", """
                        package be.appify.prefab.test;
                        import be.appify.prefab.core.domain.BinaryUpload;
                        import org.springframework.mock.web.MockMultipartFile;
                        import org.springframework.test.web.servlet.ResultActions;
                        import org.springframework.web.multipart.MultipartFile;
                        public class TestUtil {
                            public static String idOf(ResultActions result) { return ""; }
                            public static BinaryUpload upload(MultipartFile file) throws java.io.IOException {
                                return BinaryUpload.of(file.getOriginalFilename(), file.getContentType(), file.getBytes());
                            }
                            public static MockMultipartFile mockMultipartFile(String name, BinaryUpload file)
                                    throws java.io.IOException {
                                try (var content = file.content()) {
                                    return new MockMultipartFile(name, file.name(), file.contentType(), content);
                                }
                            }
                        }
                        """),
                JavaFileObjects.forSourceString(
                        "org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors", """
                                package org.springframework.security.test.web.servlet.request;
                                import org.springframework.test.web.servlet.request.RequestPostProcessor;
                                public class SecurityMockMvcRequestPostProcessors {
                                    public static RequestPostProcessor user(String username) {
                                        return request -> request;
                                    }
                                }
                                """));
        assertThat(result).succeeded();
        return result;
    }
}
