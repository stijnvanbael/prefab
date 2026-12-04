package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.processor.frontend.FrontendPlugin;
import com.google.testing.compile.JavaFileObjects;
import java.util.ArrayList;
import java.util.ServiceLoader;
import javax.tools.StandardLocation;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

class BinaryRestIntegrationTest {
    private static final String DOCUMENT = """
            package test.binary;

            import be.appify.prefab.core.annotations.Aggregate;
            import be.appify.prefab.core.annotations.Frontend;
            import be.appify.prefab.core.annotations.Generate;
            import be.appify.prefab.core.annotations.operation.Create;
            import be.appify.prefab.core.annotations.operation.Download;
            import be.appify.prefab.core.annotations.operation.GetById;
            import be.appify.prefab.core.annotations.operation.Security;
            import be.appify.prefab.core.annotations.operation.Update;
            import be.appify.prefab.core.annotations.validation.ContentType;
            import be.appify.prefab.core.annotations.validation.FileSize;
            import be.appify.prefab.core.domain.Binary;
            import be.appify.prefab.processor.assertion.AssertionPlugin;
            import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
            import be.appify.prefab.processor.mother.MotherPlugin;
            import org.springframework.data.annotation.Id;

            @Aggregate
            @GetById(frontends = Frontend.REST)
            @Generate(plugin = MotherPlugin.class, enabled = false)
            @Generate(plugin = AssertionPlugin.class, enabled = false)
            @Generate(plugin = DbMigrationPlugin.class, enabled = false)
            public record Document(@Id String id,
                    @Download(frontends = Frontend.REST, security = @Security(role = "ADMIN")) Binary file,
                    @Download Binary hidden) {
                @Create(frontends = Frontend.REST)
                public Document(@ContentType("application/pdf") @FileSize(max = 1024) Binary file,
                        Binary hidden) {
                    this("id", file, hidden);
                }

                @Update(frontends = Frontend.REST)
                public Document replace(@ContentType("application/pdf") @FileSize(max = 1024) Binary file) {
                    return new Document(id, file, hidden);
                }
            }
            """;

    @Test
    void selectedDownloadsAndMultipartInputsAreGeneratedByRest() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit")
                .compile(JavaFileObjects.forSourceString("test.binary.Document", DOCUMENT));

        assertThat(compilation).succeeded();
        var controller = assertThat(compilation)
                .generatedSourceFile("test.binary.infrastructure.http.DocumentController").contentsAsUtf8String();
        controller.contains("downloadFile(");
        controller.doesNotContain("downloadHidden(");
        controller.contains("path = \"/{id}/file\"");
        controller.contains("@PreAuthorize(\"hasRole('ADMIN')\")");
        controller.containsMatch("@ContentType\\([^)]*\"application/pdf\"[^)]*\\) @FileSize\\(max = 1024[^)]*\\) "
                + "MultipartFile file");
        controller.contains(".withFile(BinaryControllerUtil.toUpload(file))");
        var client = assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/binary/DocumentClient.java").contentsAsUtf8String();
        client.contains("downloadFile(");
        client.contains("/documents/{id}/file");
        client.contains(".roles(\"ADMIN\")");
        client.doesNotContain("downloadHidden(");
        assertThat(compilation).generatedSourceFile("test.binary.application.CreateDocumentRequest")
                .contentsAsUtf8String().contains("BinaryUpload file");
        assertThat(compilation).generatedSourceFile("test.binary.application.CreateDocumentRequest")
                .contentsAsUtf8String().contains("withFile(BinaryUpload file)");
        assertThat(compilation).generatedSourceFile("test.binary.application.DocumentService")
                .contentsAsUtf8String().doesNotContain("org.springframework.web");
    }

    @Test
    void downloadRouteOverrideIsUsedByControllerAndClient() {
        var source = DOCUMENT.replace(
                "@Download(frontends = Frontend.REST, security = @Security(role = \"ADMIN\")) Binary file",
                """
                @Download(frontends = Frontend.REST, security = @Security(role = "ADMIN"))
                @be.appify.prefab.core.annotations.rest.RestEndpoint(
                        operation = Download.class, method = "POST", path = "/{id}/content") Binary file""");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit")
                .compile(JavaFileObjects.forSourceString("test.binary.Document", source));

        assertThat(compilation).succeeded();
        var controller = assertThat(compilation)
                .generatedSourceFile("test.binary.infrastructure.http.DocumentController").contentsAsUtf8String();
        controller.contains("method = RequestMethod.POST");
        controller.contains("path = \"/{id}/content\"");
        var client = assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "test/binary/DocumentClient.java").contentsAsUtf8String();
        client.contains(".post(\"/documents/{id}/content\", id)");
    }

    @Test
    void selectedDownloadWithoutLookupReportsTheMissingDependency() {
        var source = DOCUMENT.replace("@GetById(frontends = Frontend.REST)", "");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit")
                .compile(JavaFileObjects.forSourceString("test.binary.Document", source));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("[@Download] field 'file' on Document requires the aggregate "
                + "to be annotated with @GetById");
    }

    @Test
    void hiddenDownloadWithoutLookupDoesNotCauseARestError() {
        var source = DOCUMENT.replace("@GetById(frontends = Frontend.REST)", "")
                .replace("@Download(frontends = Frontend.REST, security = @Security(role = \"ADMIN\"))",
                        "@Download(security = @Security(role = \"ADMIN\"))");
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit")
                .compile(JavaFileObjects.forSourceString("test.binary.Document", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.binary.infrastructure.http.DocumentController")
                .contentsAsUtf8String().doesNotContain("downloadFile(");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/binary/DocumentClient.java")
                .contentsAsUtf8String().doesNotContain("downloadFile(");
    }

    @Test
    void disablingBinaryPluginSuppressesDownloadControllerAndClient() {
        var source = """
                package test.binary;
                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Generate;
                import be.appify.prefab.core.annotations.operation.Download;
                import be.appify.prefab.core.annotations.operation.GetById;
                import be.appify.prefab.core.domain.Binary;
                import be.appify.prefab.processor.rest.binary.BinaryPlugin;
                import be.appify.prefab.processor.assertion.AssertionPlugin;
                import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
                import be.appify.prefab.processor.mother.MotherPlugin;
                import org.springframework.data.annotation.Id;
                @Aggregate
                @GetById
                @Generate(plugin = BinaryPlugin.class, enabled = false)
                @Generate(plugin = MotherPlugin.class, enabled = false)
                @Generate(plugin = AssertionPlugin.class, enabled = false)
                @Generate(plugin = DbMigrationPlugin.class, enabled = false)
                public record Document(@Id String id, @Download Binary file) {}
                """;
        var compilation = javac().withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forSourceString("test.binary.Document", source));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.binary.infrastructure.http.DocumentController")
                .contentsAsUtf8String().doesNotContain("downloadFile(");
        assertThat(compilation).generatedFile(StandardLocation.CLASS_OUTPUT, "test/binary/DocumentClient.java")
                .contentsAsUtf8String().doesNotContain("downloadFile(");
    }

    @Test
    void serviceAndUploadRequestRemainAvailableWithoutRest() {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class).forEach(plugins::add);
        plugins.removeIf(plugin -> plugin instanceof FrontendPlugin frontend && frontend.id().equals(Frontend.REST));
        var source = DOCUMENT.replace("frontends = Frontend.REST", "")
                .replace("@Download(, security", "@Download(security");
        var compilation = javac().withProcessors(new PrefabProcessor(plugins))
                .compile(JavaFileObjects.forSourceString("test.binary.Document", source));

        assertThat(compilation).succeeded();
        assertThat(compilation.generatedSourceFile("test.binary.infrastructure.http.DocumentController")).isEmpty();
        assertThat(compilation).generatedSourceFile("test.binary.application.CreateDocumentRequest")
                .contentsAsUtf8String().contains("BinaryUpload file");
        assertThat(compilation).generatedSourceFile("test.binary.application.CreateDocumentRequest")
                .contentsAsUtf8String().contains("withFile(BinaryUpload file)");
        assertThat(compilation).generatedSourceFile("test.binary.application.DocumentService")
                .contentsAsUtf8String().contains("storageService.store(request.file())");
        assertThat(compilation).generatedSourceFile("test.binary.application.DocumentService")
                .contentsAsUtf8String().doesNotContain("org.springframework.web");
    }
}
