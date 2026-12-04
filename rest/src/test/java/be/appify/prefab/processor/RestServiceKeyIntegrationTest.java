package be.appify.prefab.processor;

import be.appify.prefab.core.domain.BinaryUpload;
import be.appify.prefab.core.annotations.validation.FileSize;
import be.appify.prefab.core.annotations.validation.MultipartFileSizeValidator;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import jakarta.validation.Validation;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javax.tools.StandardLocation;
import org.junit.jupiter.api.Test;
import org.hibernate.validator.HibernateValidator;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockPart;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.SpringValidatorAdapter;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

class RestServiceKeyIntegrationTest {
    @Test
    void parentIsNotAReservedGeneratedServiceParameterName() {
        var source = """
                package test.keys;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.ServiceKey;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;
                @Aggregate
                public record Parcel(@Id String id, String label, long version) {
                    @Create
                    @RestEndpoint(operation = Create.class, path = "/{parent}")
                    public Parcel(@ServiceKey String parent, String label) {
                        this(parent, label, 0L);
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.keys.Parcel", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.keys.application.ParcelService")
                .contentsAsUtf8String().contains("create(String parent");
    }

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

    @Test
    void ungroupedPolymorphicClientSendsMultipartFiles() throws Exception {
        var source = """
                package test.polymorphicupload;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Generate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import be.appify.prefab.core.domain.Binary;
                import be.appify.prefab.processor.assertion.AssertionPlugin;
                import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
                import be.appify.prefab.processor.mother.MotherPlugin;
                import org.springframework.data.annotation.Id;
                @Aggregate
                @Generate(plugin = MotherPlugin.class, enabled = false)
                @Generate(plugin = AssertionPlugin.class, enabled = false)
                @Generate(plugin = DbMigrationPlugin.class, enabled = false)
                public sealed interface Document permits Document.Photo, Document.Note {
                    record Photo(@Id String id, String zone, String title, Binary file, long version)
                            implements Document {
                        @Create @RestEndpoint(operation = Create.class, path = "/photo/{zone}")
                        public Photo(@ServiceKey String tenant, String zone, String title, Binary file) {
                            this(tenant, zone, title, file, 0L);
                        }
                    }
                    record Note(@Id String id) implements Document {}
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.polymorphicupload.Document", source));
        assertThat(compilation).succeeded();
        var clientCompilation = assertClientCompiles(compilation, source, "test.polymorphicupload.Document");
        var loader = new GeneratedClasses(clientCompilation, getClass().getClassLoader());
        var serviceType = loader.loadClass("test.polymorphicupload.application.DocumentService");
        var controllerType = loader.loadClass("test.polymorphicupload.infrastructure.http.DocumentController");
        var captured = new AtomicReference<Object[]>();
        var service = mock(serviceType, invocation -> {
            captured.set(invocation.getArguments());
            return "created";
        });
        var controllerConstructor = controllerType.getDeclaredConstructor(serviceType);
        controllerConstructor.setAccessible(true);
        var mockMvc = MockMvcBuilders.standaloneSetup(controllerConstructor.newInstance(service)).build();
        var clientType = loader.loadClass("test.polymorphicupload.DocumentClient");
        var clientConstructor = clientType.getDeclaredConstructor(MockMvc.class, JsonMapper.class, List.class);
        clientConstructor.setAccessible(true);
        var client = clientConstructor.newInstance(mockMvc, new JsonMapper(), List.of());
        var file = new MockMultipartFile("file", "file.txt", "text/plain", new byte[] {1, 2});

        clientType.getMethod("createPhoto", String.class, String.class, String.class, MultipartFile.class)
                .invoke(client, "zone-a", "tenant-a", "title-a", file);

        assertThat(captured.get()[0]).isEqualTo("tenant-a");
        var request = captured.get()[1];
        assertThat(request.getClass().getMethod("zone").invoke(request)).isEqualTo("zone-a");
        assertThat(request.getClass().getMethod("title").invoke(request)).isEqualTo("title-a");
        var upload = (BinaryUpload) request.getClass().getMethod("file").invoke(request);
        assertThat(upload.name()).isEqualTo("file.txt");
        try (var content = upload.content()) {
            assertThat(content.readAllBytes()).containsExactly(1, 2);
        }
    }

    @Test
    void groupedPolymorphicClientSendsMultipartFiles() throws Exception {
        var source = """
                package test.groupedupload;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Generate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import be.appify.prefab.core.annotations.validation.FileSize;
                import be.appify.prefab.core.domain.Binary;
                import be.appify.prefab.processor.assertion.AssertionPlugin;
                import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
                import be.appify.prefab.processor.mother.MotherPlugin;
                import org.springframework.data.annotation.Id;
                @Aggregate
                @Generate(plugin = MotherPlugin.class, enabled = false)
                @Generate(plugin = AssertionPlugin.class, enabled = false)
                @Generate(plugin = DbMigrationPlugin.class, enabled = false)
                public sealed interface Document permits Document.Photo, Document.Note {
                    record Photo(@Id String id, String zone, String title, Binary file, long version)
                            implements Document {
                        @Create @RequestGroup("create")
                        @RestEndpoint(operation = Create.class, path = "/{zone}")
                        public Photo(@ServiceKey String tenant, String zone, String title, @FileSize(max = 2) Binary file) {
                            this(tenant, zone, title, file, 0L);
                        }
                    }
                    record Note(@Id String id, String zone, String title, long version) implements Document {
                        @Create @RequestGroup("create")
                        @RestEndpoint(operation = Create.class, path = "/{zone}")
                        public Note(@ServiceKey String tenant, String zone, String title) {
                            this(tenant, zone, title, 0L);
                        }
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.groupedupload.Document", source));
        assertThat(compilation).succeeded();
        var clientCompilation = assertClientCompiles(compilation, source, "test.groupedupload.Document");
        var loader = new GeneratedClasses(clientCompilation, getClass().getClassLoader());
        var serviceType = loader.loadClass("test.groupedupload.application.DocumentService");
        var controllerType = loader.loadClass("test.groupedupload.infrastructure.http.DocumentController");
        var captured = new AtomicReference<Object[]>();
        var service = mock(serviceType, invocation -> {
            captured.set(invocation.getArguments());
            return "created";
        });
        var controllerConstructor = controllerType.getDeclaredConstructor(serviceType);
        controllerConstructor.setAccessible(true);
        var validatorConfig = Validation.byProvider(HibernateValidator.class).configure();
        var mapping = validatorConfig.createConstraintMapping();
        mapping.constraintDefinition(FileSize.class).includeExistingValidators(true)
                .validatedBy(MultipartFileSizeValidator.class);
        validatorConfig.addMapping(mapping);
        var validator = new SpringValidatorAdapter(validatorConfig.buildValidatorFactory().getValidator());
        var mockMvc = MockMvcBuilders.standaloneSetup(controllerConstructor.newInstance(service))
                .setValidator(validator).build();
        var clientType = loader.loadClass("test.groupedupload.DocumentClient");
        var clientConstructor = clientType.getDeclaredConstructor(MockMvc.class, JsonMapper.class, List.class);
        clientConstructor.setAccessible(true);
        var client = clientConstructor.newInstance(mockMvc, new JsonMapper(), List.of());
        var file = new MockMultipartFile("file", "file.txt", "text/plain", new byte[] {1, 2});

        clientType.getMethod("createPhoto", String.class, String.class, String.class, MultipartFile.class)
                .invoke(client, "zone-a", "tenant-a", "title-a", file);

        assertThat(captured.get()[0]).isEqualTo("tenant-a");
        var request = captured.get()[1];
        assertThat(request.getClass().getMethod("zone").invoke(request)).isEqualTo("zone-a");
        assertThat(request.getClass().getMethod("title").invoke(request)).isEqualTo("title-a");
        var upload = (BinaryUpload) request.getClass().getMethod("file").invoke(request);
        assertThat(upload.name()).isEqualTo("file.txt");
        try (var content = upload.content()) {
            assertThat(content.readAllBytes()).containsExactly(1, 2);
        }

        clientType.getMethod("createNote", String.class, String.class, String.class)
                .invoke(client, "zone-b", "tenant-b", "title-b");
        assertThat(captured.get()[0]).isEqualTo("tenant-b");
        assertThat(captured.get()[1].getClass().getMethod("zone").invoke(captured.get()[1])).isEqualTo("zone-b");

        var photoType = loader.loadClass("test.groupedupload.infrastructure.http.CreateRequest$CreatePhotoRequest");
        var photo = photoType.getConstructor(String.class, String.class, BinaryUpload.class)
                .newInstance("tenant-c", "title-c", null);
        var json = new JsonMapper().writeValueAsBytes(photo);
        captured.set(null);
        var missingPart = mockMvc.perform(multipart("/documents/{zone}", "zone-c")
                .part(new MockPart("body", null, json, MediaType.APPLICATION_JSON)))
                .andReturn().getResponse();
        assertThat(missingPart.getStatus()).isEqualTo(400);
        assertThat(captured.get()).isNull();
        var oversized = new MockMultipartFile("file", "large.txt", "text/plain", new byte[] {1, 2, 3});
        var invalidFile = mockMvc.perform(multipart("/documents/{zone}", "zone-c")
                .file(oversized).part(new MockPart("body", null, json, MediaType.APPLICATION_JSON)))
                .andReturn().getResponse();
        assertThat(invalidFile.getStatus()).isEqualTo(400);
        assertThat(captured.get()).isNull();
        var jsonOnly = mockMvc.perform(post("/documents/{zone}", "zone-c")
                .contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse();
        assertThat(jsonOnly.getStatus()).isEqualTo(415);
        assertThat(captured.get()).isNull();
    }

    @Test
    void groupedMultipartPartsRequireCompatibleConstraints() {
        var source = """
                package test.constraints;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Generate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.validation.FileSize;
                import be.appify.prefab.core.domain.Binary;
                import be.appify.prefab.processor.assertion.AssertionPlugin;
                import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
                import be.appify.prefab.processor.mother.MotherPlugin;
                import org.springframework.data.annotation.Id;
                @Aggregate
                @Generate(plugin = MotherPlugin.class, enabled = false)
                @Generate(plugin = AssertionPlugin.class, enabled = false)
                @Generate(plugin = DbMigrationPlugin.class, enabled = false)
                public sealed interface Document permits Document.Photo, Document.Scan {
                    record Photo(@Id String id, Binary file) implements Document {
                        @Create @RequestGroup("create")
                        public Photo(@FileSize(max = 2) Binary file) { this("id", file); }
                    }

                    record Scan(@Id String id, Binary file) implements Document {
                        @Create @RequestGroup("create")
                        public Scan(@FileSize(max = %d) Binary file) { this("id", file); }
                    }
                }
                """;
        var compatible = javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("test.constraints.Document", source.formatted(2)));
        assertThat(compatible).succeeded();
        var incompatible = javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("test.constraints.Document", source.formatted(3)));
        assertThat(incompatible).failed();
        assertThat(incompatible).hadErrorContaining(
                "multipart part 'file' must be a uniquely named file with identical constraints in each variant.");
    }

    @Test
    void polymorphicUpdateClientsSendMultipartFiles() throws Exception {
        var source = """
                package test.updateupload;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Generate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import be.appify.prefab.core.annotations.validation.FileSize;
                import be.appify.prefab.core.domain.Binary;
                import be.appify.prefab.processor.assertion.AssertionPlugin;
                import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
                import be.appify.prefab.processor.mother.MotherPlugin;
                import org.springframework.data.annotation.Id;
                @Aggregate
                @Generate(plugin = MotherPlugin.class, enabled = false)
                @Generate(plugin = AssertionPlugin.class, enabled = false)
                @Generate(plugin = DbMigrationPlugin.class, enabled = false)
                public sealed interface Document permits Document.Photo, Document.Note {
                    record Photo(@Id String id, String title) implements Document {
                        @Update @RequestGroup("replace")
                        @RestEndpoint(operation = Update.class, path = "/{zone}")
                        public Photo replace(@ServiceKey String tenant, String zone, String title, @FileSize(max = 2) Binary file) {
                            return new Photo(id, title);
                        }
                        @Update @RestEndpoint(operation = Update.class, path = "/archive/{zone}")
                        public Photo archive(@ServiceKey String tenant, String zone, Binary file) { return this; }
                    }
                    record Note(@Id String id, String title) implements Document {
                        @Update @RequestGroup("replace")
                        @RestEndpoint(operation = Update.class, path = "/{zone}")
                        public Note replace(@ServiceKey String tenant, String zone, String title) {
                            return new Note(id, title);
                        }
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.updateupload.Document", source));
        assertThat(compilation).succeeded();
        var clientCompilation = assertClientCompiles(compilation, source, "test.updateupload.Document");
        var loader = new GeneratedClasses(clientCompilation, getClass().getClassLoader());
        var serviceType = loader.loadClass("test.updateupload.application.DocumentService");
        var photoType = loader.loadClass("test.updateupload.Document$Photo");
        var photo = photoType.getDeclaredConstructor(String.class, String.class).newInstance("id-a", "title-a");
        var captured = new AtomicReference<Object[]>();
        var service = mock(serviceType, invocation -> {
            captured.set(invocation.getArguments());
            return Optional.of(photo);
        });
        var controllerType = loader.loadClass("test.updateupload.infrastructure.http.DocumentController");
        var constructor = controllerType.getDeclaredConstructor(serviceType);
        constructor.setAccessible(true);
        var validatorConfig = Validation.byProvider(HibernateValidator.class).configure();
        var mapping = validatorConfig.createConstraintMapping();
        mapping.constraintDefinition(FileSize.class).includeExistingValidators(true)
                .validatedBy(MultipartFileSizeValidator.class);
        validatorConfig.addMapping(mapping);
        var validator = new SpringValidatorAdapter(validatorConfig.buildValidatorFactory().getValidator());
        var mockMvc = MockMvcBuilders.standaloneSetup(constructor.newInstance(service)).setValidator(validator).build();
        var clientType = loader.loadClass("test.updateupload.DocumentClient");
        var clientConstructor = clientType.getDeclaredConstructor(MockMvc.class, JsonMapper.class, List.class);
        clientConstructor.setAccessible(true);
        var client = clientConstructor.newInstance(mockMvc, new JsonMapper(), List.of());
        var file = new MockMultipartFile("file", "file.txt", "text/plain", new byte[] {1, 2});

        clientType.getMethod("photoReplace", String.class, String.class, String.class, String.class, MultipartFile.class)
                .invoke(client, "id-a", "zone-a", "tenant-a", "title-a", file);
        assertThat(captured.get()[1]).isEqualTo("tenant-a");
        var request = captured.get()[2];
        assertThat(request.getClass().getMethod("zone").invoke(request)).isEqualTo("zone-a");
        var upload = (BinaryUpload) request.getClass().getMethod("file").invoke(request);
        assertThat(upload.name()).isEqualTo("file.txt");
        try (var content = upload.content()) {
            assertThat(content.readAllBytes()).containsExactly(1, 2);
        }

        clientType.getMethod("photoArchive", String.class, String.class, String.class, MultipartFile.class)
                .invoke(client, "id-a", "zone-b", "tenant-b", file);
        assertThat(captured.get()[1]).isEqualTo("tenant-b");
        upload = (BinaryUpload) captured.get()[2].getClass().getMethod("file").invoke(captured.get()[2]);
        assertThat(upload.name()).isEqualTo("file.txt");

        clientType.getMethod("noteReplace", String.class, String.class, String.class, String.class)
                .invoke(client, "id-a", "zone-c", "tenant-c", "note");
        assertThat(captured.get()[1]).isEqualTo("tenant-c");
        assertThat(captured.get()[2].getClass().getMethod("title").invoke(captured.get()[2])).isEqualTo("note");

        var requestType = loader.loadClass("test.updateupload.infrastructure.http.ReplaceRequest$PhotoReplaceRequest");
        var body = requestType.getConstructor(String.class, String.class, BinaryUpload.class)
                .newInstance("tenant-d", "title-d", null);
        var json = new JsonMapper().writeValueAsBytes(body);
        captured.set(null);
        var missing = mockMvc.perform(multipart(HttpMethod.PUT, "/documents/{id}/{zone}", "id-a", "zone-d")
                .part(new MockPart("body", null, json, MediaType.APPLICATION_JSON))).andReturn().getResponse();
        assertThat(missing.getStatus()).isEqualTo(400);
        assertThat(captured.get()).isNull();
        var oversized = new MockMultipartFile("file", "large.txt", "text/plain", new byte[] {1, 2, 3});
        var invalid = mockMvc.perform(multipart(HttpMethod.PUT, "/documents/{id}/{zone}", "id-a", "zone-d")
                .file(oversized).part(new MockPart("body", null, json, MediaType.APPLICATION_JSON)))
                .andReturn().getResponse();
        assertThat(invalid.getStatus()).isEqualTo(400);
        assertThat(captured.get()).isNull();
        var jsonOnly = mockMvc.perform(put("/documents/{id}/{zone}", "id-a", "zone-d")
                .contentType(MediaType.APPLICATION_JSON).content(json)).andReturn().getResponse();
        assertThat(jsonOnly.getStatus()).isEqualTo(415);
        assertThat(captured.get()).isNull();
    }

    @Test
    void groupedUpdateMultipartPartsRequireCompatibleConstraints() {
        var source = """
                package test.updateconstraints;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Generate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.validation.FileSize;
                import be.appify.prefab.core.domain.Binary;
                import be.appify.prefab.processor.assertion.AssertionPlugin;
                import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
                import be.appify.prefab.processor.mother.MotherPlugin;
                import org.springframework.data.annotation.Id;
                @Aggregate
                @Generate(plugin = MotherPlugin.class, enabled = false)
                @Generate(plugin = AssertionPlugin.class, enabled = false)
                @Generate(plugin = DbMigrationPlugin.class, enabled = false)
                public sealed interface Document permits Document.Photo, Document.Scan {
                    record Photo(@Id String id) implements Document {
                        @Update @RequestGroup("replace")
                        public Photo replace(@FileSize(max = 2) Binary file) { return this; }
                    }
                    record Scan(@Id String id) implements Document {
                        @Update @RequestGroup("replace")
                        public Scan replace(@FileSize(max = %d) Binary file) { return this; }
                    }
                }
                """;
        var compatible = javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("test.updateconstraints.Document", source.formatted(2)));
        assertThat(compatible).succeeded();
        var incompatible = javac().withProcessors(new PrefabProcessor()).compile(
                JavaFileObjects.forSourceString("test.updateconstraints.Document", source.formatted(3)));
        assertThat(incompatible).failed();
        assertThat(incompatible).hadErrorContaining(
                "multipart part 'file' must be a uniquely named file with identical constraints in each variant.");
    }

    @Test
    void groupedMultipartCreateAvoidsRouteVariableCollisions() throws Exception {
        var source = """
                package test.uploadnames;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Generate;
                import be.appify.prefab.core.annotations.operation.*;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import be.appify.prefab.core.domain.Binary;
                import be.appify.prefab.processor.assertion.AssertionPlugin;
                import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
                import be.appify.prefab.processor.mother.MotherPlugin;
                import org.springframework.data.annotation.Id;
                @Aggregate
                @Generate(plugin = MotherPlugin.class, enabled = false)
                @Generate(plugin = AssertionPlugin.class, enabled = false)
                @Generate(plugin = DbMigrationPlugin.class, enabled = false)
                public sealed interface Document permits Document.Photo, Document.Note {
                    record Photo(@Id String id) implements Document {
                        @Create @RequestGroup("create")
                        @RestEndpoint(operation = Create.class, path = "/{r}/{result}/{upload}")
                        public Photo(String r, String result, String upload, Binary file) { this("id"); }
                    }
                    record Note(@Id String id) implements Document {
                        @Create @RequestGroup("create")
                        @RestEndpoint(operation = Create.class, path = "/{r}/{result}/{upload}")
                        public Note(String r, String result, String upload, String title) { this("id"); }
                    }
                }
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.uploadnames.Document", source));
        assertThat(compilation).succeeded();
        assertThat(assertClientCompiles(compilation, source, "test.uploadnames.Document")).succeeded();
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
