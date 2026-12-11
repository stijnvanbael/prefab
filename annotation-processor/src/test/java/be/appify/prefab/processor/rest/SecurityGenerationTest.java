package be.appify.prefab.processor.rest;

import be.appify.prefab.processor.PrefabProcessor;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.processor.test.ProcessorTestUtil.generatedSourceContaining;
import static be.appify.prefab.processor.test.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class SecurityGenerationTest {

    @Test
    void securitySettingsGenerateExpectedControllerAndTestClientSecurity() throws Exception {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/security/source/Document.java"));

        assertThat(compilation).succeeded();

        assertThat(compilation).generatedSourceFile("rest.security.application.CreateDocumentRequest")
                .contentsAsUtf8String().contains("return toBuilder().attachment(attachment).build()");

        var controllerSource = compilation.generatedSourceFile("rest.security.infrastructure.http.DocumentController")
                .orElseThrow()
                .getCharContent(false)
                .toString();
        Assertions.assertTrue(controllerSource.contains("@PreAuthorize(\"hasRole('READER')\")"));
        Assertions.assertTrue(controllerSource.contains("@PreAuthorize(\"permitAll()\")"));
        Assertions.assertTrue(controllerSource.contains("@PreAuthorize(\"hasAuthority('ROLE_EDITOR')\")"));
        Assertions.assertTrue(controllerSource.contains("@PreAuthorize(\"hasRole('EDITOR')\")"));
        Assertions.assertTrue(controllerSource.contains("@PreAuthorize(\"hasRole('SEARCHER')\")"));
        Assertions.assertTrue(controllerSource.contains("@PreAuthorize(\"hasAuthority('ROLE_ATTACHMENT_READ')\")"));
        Assertions.assertTrue(controllerSource.contains("@PreAuthorize(\"hasAuthority('ROLE_STREAM')\")"));

        var clientSource = generatedSourceContaining(compilation, "class DocumentClient");
        Assertions.assertTrue(clientSource.contains(".roles(\"READER\")"));
        Assertions.assertTrue(clientSource.contains(".authorities(new SimpleGrantedAuthority(\"ROLE_EDITOR\"))"));
        Assertions.assertTrue(clientSource.contains(".roles(\"SEARCHER\")"));
        Assertions.assertTrue(clientSource.contains(".authorities(new SimpleGrantedAuthority(\"ROLE_ATTACHMENT_READ\"))"));
        Assertions.assertTrue(clientSource.contains("public DocumentClient as(RequestPostProcessor... requestPostProcessors)"));
        Assertions.assertTrue(clientSource.contains("private RequestPostProcessor applySecurityOverride(RequestPostProcessor defaultPostProcessor)"));
        Assertions.assertTrue(clientSource.contains(".with(applySecurityOverride(SecurityMockMvcRequestPostProcessors.user(\"test\").roles(\"READER\")))"));
        Assertions.assertTrue(clientSource.contains("@Autowired"));
    }

    @Test
    void securitySettingsRejectMixedAuthorityAndRole() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/security/invalidmixed/source/InvalidDocument.java"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("[@Security]");
        assertThat(compilation).hadErrorContaining("only one of authority or role can be specified");
    }

    @Test
    void publicAccessGeneratesPermitAllWithoutAWarning() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/security/source/Document.java"));

        assertThat(compilation).succeeded();
        assertThat(compilation).hadWarningCount(0);
    }

    @Test
    void enabledFalseAloneStillCompilesButWarnsThatItDoesNotDeclareThePublicEndpoint() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/security/legacypublic/source/LegacyDocument.java"));

        assertThat(compilation).succeeded();
        assertThat(compilation).hadWarningContaining("enabled = false removes the authorization rule");
        assertThat(compilation).hadWarningContaining("publicAccess = true");
    }

    @Test
    void publicAccessCannotBeCombinedWithARoleOrAuthority() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/security/invalidpublic/source/InvalidPublicDocument.java"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("publicAccess = true cannot be combined with authority or role");
    }
}
