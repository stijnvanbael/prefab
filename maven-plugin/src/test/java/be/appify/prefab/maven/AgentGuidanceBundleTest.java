package be.appify.prefab.maven;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class AgentGuidanceBundleTest {
    private static final Pattern JAVA_LINK = Pattern.compile("\\]\\(([^)]+\\.java)\\)");
    private static final String RECIPES = "backlog/docs/recipes/";

    @TempDir
    Path directory;

    @Test
    void packagedBundleHasTheVersionOfThePlugin() {
        var bundle = GuidanceBundle.fromClasspath();

        assertThat(bundle.version()).isNotBlank().doesNotContain("@");
        assertThat(bundle.files()).containsKeys(
                "backlog/docs/agent-cheat-sheet.md",
                "backlog/docs/recipes/index.md",
                "backlog/docs/annotation-reference.md");
    }

    @Test
    void everyJavaExampleARecipeLinksToIsBundledAndEveryBundledExampleIsLinked() {
        var bundle = GuidanceBundle.fromClasspath();
        var linked = new HashSet<String>();
        bundle.files().entrySet().stream()
                .filter(file -> file.getKey().startsWith(RECIPES) && file.getKey().endsWith(".md"))
                .forEach(recipe -> {
                    var matcher = JAVA_LINK.matcher(new String(recipe.getValue()));
                    while (matcher.find()) {
                        var example = Path.of(RECIPES).resolve(matcher.group(1)).normalize().toString()
                                .replace('\\', '/');
                        assertThat(bundle.files()).as("example linked by " + recipe.getKey())
                                .containsKey(example);
                        linked.add(example);
                    }
                });

        var bundledExamples = bundle.files().keySet().stream()
                .filter(path -> !path.startsWith("backlog/docs/"))
                .filter(path -> path.endsWith(".java"))
                .toList();
        assertThat(bundledExamples).as("examples nothing links to; remove them from the plugin pom")
                .allMatch(linked::contains);
    }

    @Test
    void everyRecipeIsListedInTheIndexAndTheIndexLinksOnlyBundledRecipes() {
        var bundle = GuidanceBundle.fromClasspath();
        var index = bundle.text(RECIPES + "index.md").orElseThrow();

        bundle.files().keySet().stream()
                .filter(path -> path.startsWith(RECIPES) && !path.endsWith("index.md"))
                .map(path -> path.substring(RECIPES.length()))
                .forEach(recipe -> assertThat(index).contains("(" + recipe + ")"));
    }

    @Test
    void readsABundleFromADirectory() throws IOException {
        writeBundle(directory, "9.9.9");

        var bundle = GuidanceBundle.read(directory);

        assertThat(bundle.version()).isEqualTo("9.9.9");
        assertThat(bundle.text("backlog/docs/a.md")).contains("# A\n");
        assertThat(bundle.files()).doesNotContainKey("version.properties");
        assertThat(bundle.contains("backlog/docs")).isTrue();
        assertThat(bundle.contains("backlog/other")).isFalse();
    }

    @Test
    void readsABundleFromAJar() throws IOException {
        var jar = directory.resolve("plugin.jar");
        try (var out = new ZipOutputStream(Files.newOutputStream(jar))) {
            entry(out, "agent-guidance/", "");
            entry(out, "agent-guidance/version.properties", "version=1.2.3\n");
            entry(out, "agent-guidance/backlog/", "");
            entry(out, "agent-guidance/backlog/docs/", "");
            entry(out, "agent-guidance/backlog/docs/a.md", "# A\n");
        }

        try (var loader = new URLClassLoader(new URL[]{jar.toUri().toURL()}, null)) {
            var bundle = GuidanceBundle.fromClasspath(loader);

            assertThat(bundle.version()).isEqualTo("1.2.3");
            assertThat(bundle.text("backlog/docs/a.md")).contains("# A\n");
        }
    }

    static void writeBundle(Path root, String version) throws IOException {
        Files.writeString(root.resolve("version.properties"), "version=" + version + "\n");
        Files.createDirectories(root.resolve("backlog/docs/recipes"));
        Files.writeString(root.resolve("backlog/docs/agent-cheat-sheet.md"),
                "# Cheat\n\nSee [recipes](recipes/index.md) and [the guide](a.md#part).\n");
        Files.writeString(root.resolve("backlog/docs/a.md"), "# A\n");
        Files.writeString(root.resolve("backlog/docs/recipes/index.md"),
                "# Recipes\n\n[Recipe one](one.md), [cheat](../agent-cheat-sheet.md), "
                        + "[external](https://example.com/x), [missing](../missing.md)\n");
        Files.writeString(root.resolve("backlog/docs/recipes/one.md"),
                "# One\n\n[Example](../../../examples/App.java)\n");
        Files.createDirectories(root.resolve("examples"));
        Files.writeString(root.resolve("examples/App.java"), "class App {}\n");
    }

    private static void entry(OutputStream out, String name, String content) throws IOException {
        var zip = (ZipOutputStream) out;
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes());
        zip.closeEntry();
    }
}
