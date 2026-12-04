package be.appify.prefab.benchmark;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BenchmarkAnnotationMigrationTest {
    private static final Pattern UPDATE = Pattern.compile("@Update\\s*\\((?:[^()]|\\([^()]*\\))*\\)");
    private static final Pattern ROUTE_ATTRIBUTE = Pattern.compile("\\b(?:method|path)\\s*=");
    private static final Pattern LEGACY_IMPORT = Pattern.compile(
            "import\\s+(?:static\\s+)?be\\.appify\\.prefab\\.core\\.annotations\\.rest\\."
                    + "(?:Create|Update|Delete|GetById|GetList|Filter|Filters|Security|Parent|ViewOf|Streaming"
                    + "|Download|Autocomplete|SortOrder)\\b");

    @Test
    void benchmarkSourcesUseCurrentOperationAnnotations() throws Exception {
        var benchmark = BenchmarkPaths.discover(Path.of(".")).repository().resolve("benchmark");
        try (var files = Files.walk(benchmark)) {
            for (var file : files.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> !hasTargetDirectory(path))
                    .toList()) {
                var source = Files.readString(file);
                assertThat(LEGACY_IMPORT.matcher(source).find()).as(file.toString()).isFalse();
                var updates = UPDATE.matcher(source);
                while (updates.find()) {
                    assertThat(ROUTE_ATTRIBUTE.matcher(updates.group()).find())
                            .as(file.toString())
                            .isFalse();
                }
            }
        }
    }

    private static boolean hasTargetDirectory(Path path) {
        for (var part : path) {
            if (part.toString().equals("target")) {
                return true;
            }
        }
        return false;
    }
}
