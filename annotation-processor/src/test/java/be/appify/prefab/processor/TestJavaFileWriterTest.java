package be.appify.prefab.processor;
import com.palantir.javapoet.TypeSpec;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

@SuppressWarnings("ResultOfMethodCallIgnored")
class TestJavaFileWriterTest {
    @TempDir
    File tempDir;
    @Test
    void regeneratesChangedOutputButDoesNotTouchUnchangedOutput() throws Exception {
        var outputPath = new File(tempDir, "target/prefab-test-sources/com/example");
        outputPath.mkdirs();
        var existingFile = new File(outputPath, "MyClass.java");
        Files.writeString(existingFile.toPath(), "// existing content");
        var writer = new TestJavaFileWriterFixture(tempDir.getAbsolutePath());
        var type = TypeSpec.classBuilder("MyClass").addModifiers(Modifier.PUBLIC).build();
        writer.writeFile("com.example", "MyClass", type);
        assertTrue(Files.readString(existingFile.toPath()).contains("public class MyClass"));
        var time = java.nio.file.attribute.FileTime.fromMillis(1000L);
        Files.setLastModifiedTime(existingFile.toPath(), time);
        writer.writeFile("com.example", "MyClass", type);
        assertEquals(time, Files.getLastModifiedTime(existingFile.toPath()));
    }
    @Test
    void skipsWritingWhenManualOverrideExistsInSrcTestJava() throws Exception {
        var manualOverridePath = new File(tempDir, "src/test/java/com/example");
        manualOverridePath.mkdirs();
        var manualFile = new File(manualOverridePath, "MyClass.java");
        Files.writeString(manualFile.toPath(), "// manual override");
        var writer = new TestJavaFileWriterFixture(tempDir.getAbsolutePath());
        var staleOutput = tempDir.toPath().resolve("target/prefab-test-sources/com/example/MyClass.java");
        Files.createDirectories(staleOutput.getParent());
        Files.writeString(staleOutput, "old generated output");
        var captured = new ByteArrayOutputStream();
        var originalOut = System.out;
        System.setOut(new PrintStream(captured));
        try {
            writer.writeFile("com.example", "MyClass", TypeSpec.classBuilder("MyClass")
                    .addModifiers(Modifier.PUBLIC)
                    .build());
        } finally {
            System.setOut(originalOut);
        }
        var generatedFile = new File(tempDir, "target/prefab-test-sources/com/example/MyClass.java");
        assertFalse(generatedFile.exists(), "Generated file should not be created when manual override exists in src/test/java");
        assertEquals("// manual override", Files.readString(manualFile.toPath()));
        assertTrue(captured.toString().contains("MyClass"), "Expected skip message to mention MyClass");
        assertTrue(captured.toString().contains("src/test/java"), "Expected skip message to mention src/test/java");
    }
    @Test
    void writesFileWhenItDoesNotExist() {
        var outputPath = new File(tempDir, "target/prefab-test-sources/com/example");
        outputPath.mkdirs();
        var expectedFile = new File(outputPath, "NewClass.java");
        assertFalse(expectedFile.exists(), "File should not exist before generation");
        var writer = new TestJavaFileWriterFixture(tempDir.getAbsolutePath());
        writer.writeFile("com.example", "NewClass", TypeSpec.classBuilder("NewClass")
                .addModifiers(Modifier.PUBLIC)
                .build());
        assertTrue(expectedFile.exists(), "Generated file should have been created");
    }

    @Test
    void extractsRootPathFromWindowsStyleSourceUriPath() {
        var rootPath = TestJavaFileWriter.rootPathFromSourcePath(
                "/Z:/workspace/project/examples/avro/src/main/java/be/appify/prefab/example/avro/cashregister/CashRegister.java");
        assertTrue(rootPath.isPresent(), "Expected source root to be detected from Windows URI path");
        assertEquals("Z:/workspace/project/examples/avro", rootPath.get(), "Expected leading slash before drive letter to be removed and source root extracted");
    }

    @Test
    void extractsRootPathFromBackslashSeparatedSourcePath() {
        var rootPath = TestJavaFileWriter.rootPathFromSourcePath(
                "Z:\\workspace\\project\\examples\\avro\\src\\test\\java\\be\\appify\\prefab\\example\\avro\\cashregister\\CashRegisterTest.java");
        assertTrue(rootPath.isPresent(), "Expected source root to be detected from backslash path");
        assertEquals("Z:/workspace/project/examples/avro", rootPath.get(), "Expected root path before src/test/java marker");
    }

    @Test
    void sourcePathOfAnUnresolvedTypeIsEmptyInsteadOfFailing() {
        // An IDE compiles in another order than Maven, so a referenced type may not resolve yet. javac's
        // Elements.getFileObjectOf throws a NullPointerException for the element of such an error type.
        var probe = new SourcePathProbe();

        compile(probe, "package shop; public class Order { Missing missing; }");

        assertThat(probe.failure).isNull();
        assertThat(probe.paths).containsExactly(Optional.empty());
    }

    private static void compile(SourcePathProbe probe, String source) {
        var file = new SimpleJavaFileObject(URI.create("string:///shop/Order.java"), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                return source;
            }
        };
        var task = ToolProvider.getSystemJavaCompiler()
                .getTask(null, null, new DiagnosticCollector<>(), List.of("-proc:only"), null, List.of(file));
        task.setProcessors(List.of(probe));
        task.call();
    }

    /** Resolves the source path of the type of every field it sees, as the generators do for originating elements. */
    private static class SourcePathProbe extends AbstractProcessor {
        private final List<Optional<Path>> paths = new ArrayList<>();
        private Throwable failure;

        @Override
        public Set<String> getSupportedAnnotationTypes() {
            return Set.of("*");
        }

        @Override
        public SourceVersion getSupportedSourceVersion() {
            return SourceVersion.latestSupported();
        }

        @Override
        public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnvironment) {
            var context = new PrefabContext(processingEnv, List.of(), roundEnvironment);
            roundEnvironment.getRootElements().stream()
                    .flatMap(root -> root.getEnclosedElements().stream())
                    .filter(VariableElement.class::isInstance)
                    .map(field -> ((DeclaredType) field.asType()).asElement())
                    .map(TypeElement.class::cast)
                    .forEach(type -> {
                        try {
                            paths.add(TestJavaFileWriter.sourcePath(context, type));
                        } catch (RuntimeException e) {
                            failure = e;
                        }
                    });
            return false;
        }
    }

    /**
     * Test-scoped subclass that overrides path resolution so tests do not rely on the real file system layout
     * (i.e., src/main/java paths from real source compilation).
     */
    private static class TestJavaFileWriterFixture extends TestJavaFileWriter {
        private final String fixedRootPath;
        TestJavaFileWriterFixture(String rootPath) {
            super(null, null);
            this.fixedRootPath = rootPath;
        }
        @Override
        public java.util.Optional<String> getRootPath() {
            return java.util.Optional.of(fixedRootPath);
        }
    }
}