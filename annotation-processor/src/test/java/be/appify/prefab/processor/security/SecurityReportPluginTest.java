package be.appify.prefab.processor.security;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static be.appify.prefab.processor.test.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

class SecurityReportPluginTest {
    private static final String RESOURCE = "prefab/security-report.md";
    private static final String SOURCE = "securityreport/source/Article.java";

    @Test
    void listsEveryOperationWithMethodPathRuleAndFrontends() throws IOException {
        var report = reportOf(compile());

        assertThat(report)
                .contains("| Aggregate | Operation | Method | Path | Rule | Anonymous | Frontends |")
                .contains("| Article | create | POST | `/articles` | authenticated | no | rest |")
                .contains("| Article | rename | PUT | `/articles/{id}` | authority SCOPE_articles.write | no | rest |")
                .contains("| Article | delete | DELETE | `/articles/{id}` | role ADMIN | no | rest |");
    }

    @Test
    void marksOperationsWithoutAuthorizationAndSaysWhetherTheyAreDeclaredPublic() throws IOException {
        var report = reportOf(compile());

        assertThat(report)
                .contains("| Article | getById | GET | `/articles/{id}` | public | ANONYMOUS (declared public) | rest |")
                .contains("| Article | getList | GET | `/articles` | anonymous, not declared public "
                        + "| ANONYMOUS (not declared public) | rest |")
                .contains("- Reachable without authentication: 2 (1 declared public, 1 not declared public)");
    }

    @Test
    void isDeterministic() throws IOException {
        assertThat(reportOf(compile())).isEqualTo(reportOf(compile()));
    }

    @Test
    void canBeDisabledWithAProcessorOption() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.plugin.securityreport.enabled=false")
                .compile(sourceOf(SOURCE));

        assertThat(compilation).succeeded();
        assertThat(compilation.generatedFile(StandardLocation.CLASS_OUTPUT, RESOURCE)).isEmpty();
    }

    @Test
    void writesBelowTargetWhenOutputIsAFileSystemDirectory(@TempDir Path temp) throws IOException {
        var classes = Files.createDirectories(temp.resolve("target").resolve("classes"));
        var source = temp.resolve("Article.java");
        Files.writeString(source, sourceOf(SOURCE).getCharContent(true));
        var compiler = ToolProvider.getSystemJavaCompiler();

        var result = compiler.run(null, null, null, Stream.of("-d", classes.toString(),
                "-processor", PrefabProcessor.class.getName(), source.toString()).toArray(String[]::new));

        assertThat(result).isZero();
        assertThat(Files.readString(temp.resolve("target/prefab/security-report.md"), StandardCharsets.UTF_8))
                .contains("| Article | getById | GET | `/articles/{id}` |");
    }

    private static Compilation compile() {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(sourceOf(SOURCE));
        assertThat(compilation).succeeded();
        return compilation;
    }

    private static String reportOf(Compilation compilation) throws IOException {
        var file = compilation.generatedFile(StandardLocation.CLASS_OUTPUT, RESOURCE);
        assertThat(file).isPresent();
        return file.orElseThrow().getCharContent(true).toString();
    }
}
