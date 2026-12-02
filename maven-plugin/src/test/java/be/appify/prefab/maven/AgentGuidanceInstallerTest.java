package be.appify.prefab.maven;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class AgentGuidanceInstallerTest {
    private static final Pattern LINK = Pattern.compile("\\]\\(([^)\\s]+)\\)");

    @TempDir
    Path directory;

    Path bundleDirectory;
    Path project;

    @BeforeEach
    void setUp() throws IOException {
        bundleDirectory = Files.createDirectories(directory.resolve("bundle"));
        project = Files.createDirectories(directory.resolve("project"));
        AgentGuidanceBundleTest.writeBundle(bundleDirectory, "1.0.0");
    }

    @Test
    void installsDocsRulesAndAgentsBlockIntoAFreshProject() throws IOException {
        var report = installer().install(project, GuidanceTarget.DEFAULTS);

        assertThat(report.version()).isEqualTo("1.0.0");
        assertThat(report.skipped()).isEmpty();
        assertThat(project.resolve("docs/prefab/agent-cheat-sheet.md")).exists();
        assertThat(project.resolve("docs/prefab/recipes/one.md")).exists();
        assertThat(project.resolve("docs/prefab/sources/examples/App.java")).exists();
        assertThat(Files.readString(project.resolve("docs/prefab/guidance-manifest.txt")))
                .contains("version=1.0.0")
                .contains("docs/prefab/recipes/one.md")
                .contains(".claude/rules/prefab.md")
                .doesNotContain("AGENTS.md");
        var rules = Files.readString(project.resolve(".claude/rules/prefab.md"));
        assertThat(rules).contains("# Cheat").contains("# Recipes").contains("prefab-agent-guidance: generated");
        assertThat(Files.readString(project.resolve("AGENTS.md")))
                .startsWith(AgentGuidanceInstaller.BLOCK_BEGIN)
                .contains("docs/prefab/agent-cheat-sheet.md", "target/prefab/agent-context.md")
                .endsWith(AgentGuidanceInstaller.BLOCK_END + "\n");
    }

    @Test
    void rewritesLinksSoTheyResolveFromTheirNewLocation() throws IOException {
        installer().install(project, GuidanceTarget.DEFAULTS);

        assertThat(Files.readString(project.resolve("docs/prefab/recipes/one.md")))
                .contains("](../sources/examples/App.java)");
        assertThat(Files.readString(project.resolve("docs/prefab/recipes/index.md")))
                .contains("](one.md)", "](../agent-cheat-sheet.md)", "](https://example.com/x)", "](../missing.md)");
        assertThat(Files.readString(project.resolve(".claude/rules/prefab.md")))
                .contains("](../../docs/prefab/recipes/index.md)", "](../../docs/prefab/a.md#part)",
                        "](../../docs/prefab/recipes/one.md)");
    }

    @Test
    void neverChangesWhatTheDeveloperWroteInAgentsMd() throws IOException {
        var own = "# Our rules\n\nUse tabs.\n\n## Testing\n\nWrite tests first.\n";
        Files.writeString(project.resolve("AGENTS.md"), own);

        var first = installer().install(project, GuidanceTarget.DEFAULTS);
        var afterFirst = Files.readString(project.resolve("AGENTS.md"));
        var second = installer().install(project, GuidanceTarget.DEFAULTS);

        assertThat(first.written()).contains("AGENTS.md");
        assertThat(afterFirst).startsWith(own + "\n").contains(AgentGuidanceInstaller.BLOCK_BEGIN);
        assertThat(second.unchanged()).contains("AGENTS.md");
        assertThat(Files.readString(project.resolve("AGENTS.md"))).isEqualTo(afterFirst);
    }

    @Test
    void updatesOnlyTheMarkedBlockWhenTheVersionChanges() throws IOException {
        var before = "# Before\n\n";
        var after = "\n## After\n\nKeep me.\n";
        Files.writeString(project.resolve("AGENTS.md"), before);
        installer().install(project, GuidanceTarget.DEFAULTS);
        Files.writeString(project.resolve("AGENTS.md"),
                Files.readString(project.resolve("AGENTS.md")) + after);

        AgentGuidanceBundleTest.writeBundle(bundleDirectory, "2.0.0");
        installer().install(project, GuidanceTarget.DEFAULTS);

        var agents = Files.readString(project.resolve("AGENTS.md"));
        assertThat(agents).startsWith(before).endsWith(after).contains("Prefab 2.0.0").doesNotContain("1.0.0");
    }

    @Test
    void doesNotOverwriteAFileTheDeveloperOwns() throws IOException {
        Files.createDirectories(project.resolve(".claude/rules"));
        Files.writeString(project.resolve(".claude/rules/prefab.md"), "my own prefab rules\n");
        Files.createDirectories(project.resolve("docs/prefab"));
        Files.writeString(project.resolve("docs/prefab/a.md"), "my own notes\n");

        var report = installer().install(project, GuidanceTarget.DEFAULTS);

        assertThat(Files.readString(project.resolve(".claude/rules/prefab.md"))).isEqualTo("my own prefab rules\n");
        assertThat(Files.readString(project.resolve("docs/prefab/a.md"))).isEqualTo("my own notes\n");
        assertThat(report.skipped()).hasSize(2)
                .anyMatch(entry -> entry.startsWith(".claude/rules/prefab.md: "))
                .anyMatch(entry -> entry.startsWith("docs/prefab/a.md: "));
        assertThat(Files.readString(project.resolve("docs/prefab/guidance-manifest.txt")))
                .doesNotContain(".claude/rules/prefab.md")
                .doesNotContain("docs/prefab/a.md");
    }

    @Test
    void updatingReplacesOldFilesAndRemovesTheOnesTheNewVersionDropped() throws IOException {
        installer().install(project, GuidanceTarget.DEFAULTS);
        Files.delete(bundleDirectory.resolve("backlog/docs/recipes/one.md"));
        Files.delete(bundleDirectory.resolve("examples/App.java"));
        Files.writeString(bundleDirectory.resolve("backlog/docs/a.md"), "# A, newer\n");
        Files.writeString(bundleDirectory.resolve("version.properties"), "version=1.1.0\n");

        var report = installer().install(project, GuidanceTarget.DEFAULTS);

        assertThat(report.removed()).containsExactlyInAnyOrder(
                "docs/prefab/recipes/one.md", "docs/prefab/sources/examples/App.java");
        assertThat(report.written()).contains("docs/prefab/a.md", ".claude/rules/prefab.md", "AGENTS.md");
        assertThat(project.resolve("docs/prefab/recipes/one.md")).doesNotExist();
        assertThat(project.resolve("docs/prefab/sources")).doesNotExist();
        assertThat(Files.readString(project.resolve("docs/prefab/a.md"))).isEqualTo("# A, newer\n");
        assertThat(Files.readString(project.resolve("docs/prefab/guidance-manifest.txt"))).contains("version=1.1.0");
    }

    @Test
    void anotherRunWithTheSameVersionChangesNothing() {
        installer().install(project, GuidanceTarget.DEFAULTS);

        var report = installer().install(project, GuidanceTarget.DEFAULTS);

        assertThat(report.written()).isEmpty();
        assertThat(report.removed()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.unchanged()).contains("AGENTS.md", ".claude/rules/prefab.md", "docs/prefab/a.md");
    }

    @Test
    void leavesAgentsMdAloneWhenItsMarkersAreDamaged() throws IOException {
        var damaged = "# Ours\n" + AgentGuidanceInstaller.BLOCK_BEGIN + "\nhalf a block\n";
        Files.writeString(project.resolve("AGENTS.md"), damaged);

        var report = installer().install(project, GuidanceTarget.DEFAULTS);

        assertThat(Files.readString(project.resolve("AGENTS.md"))).isEqualTo(damaged);
        assertThat(report.skipped()).singleElement().satisfies(entry -> assertThat(entry).startsWith("AGENTS.md: "));
    }

    @Test
    void installsCopilotAndCursorInstructionsWithTheirFrontMatter() throws IOException {
        installer().install(project, EnumSet.of(GuidanceTarget.COPILOT, GuidanceTarget.CURSOR));

        assertThat(Files.readString(project.resolve(".github/instructions/prefab.instructions.md")))
                .startsWith("---\napplyTo: \"**\"\n---\n")
                .contains("# Cheat");
        assertThat(Files.readString(project.resolve(".cursor/rules/prefab.mdc")))
                .startsWith("---\n").contains("alwaysApply: true").contains("# Recipes");
        assertThat(project.resolve(".claude")).doesNotExist();
        assertThat(project.resolve("AGENTS.md")).doesNotExist();
    }

    @Test
    void droppingATargetRemovesItsInstructionFileOnTheNextRun() {
        installer().install(project, EnumSet.of(GuidanceTarget.CLAUDE, GuidanceTarget.CURSOR));

        var report = installer().install(project, EnumSet.of(GuidanceTarget.CLAUDE));

        assertThat(report.removed()).containsExactly(".cursor/rules/prefab.mdc");
        assertThat(project.resolve(".cursor")).doesNotExist();
    }

    @Test
    void removesOnlyItsOwnBlockFromAgentsMdWhenTheTargetIsDropped() throws IOException {
        var own = "# Our rules\n\nUse tabs.\n";
        Files.writeString(project.resolve("AGENTS.md"), own);
        installer().install(project, GuidanceTarget.DEFAULTS);

        var report = installer().install(project, EnumSet.of(GuidanceTarget.CLAUDE));

        assertThat(Files.readString(project.resolve("AGENTS.md"))).isEqualTo(own);
        assertThat(report.removed()).contains("AGENTS.md (Prefab block)");
    }

    @Test
    void deletesAgentsMdWhenOnlyItsOwnBlockWasInIt() {
        installer().install(project, GuidanceTarget.DEFAULTS);

        installer().install(project, EnumSet.of(GuidanceTarget.CLAUDE));

        assertThat(project.resolve("AGENTS.md")).doesNotExist();
    }

    @Test
    void neverWritesThroughSymbolicLinks() throws IOException {
        var elsewhere = Files.createDirectories(directory.resolve("elsewhere"));
        Files.createSymbolicLink(project.resolve(".claude"), elsewhere);
        Files.writeString(directory.resolve("CLAUDE.md"), "protected\n");
        Files.createSymbolicLink(project.resolve("AGENTS.md"), directory.resolve("CLAUDE.md"));

        var report = installer().install(project, GuidanceTarget.DEFAULTS);

        assertThat(report.skipped()).anyMatch(entry -> entry.startsWith(".claude/rules/prefab.md: "))
                .anyMatch(entry -> entry.startsWith("AGENTS.md: "));
        assertThat(elsewhere.resolve("rules")).doesNotExist();
        assertThat(Files.readString(directory.resolve("CLAUDE.md"))).isEqualTo("protected\n");
        assertThat(project.resolve("docs/prefab/a.md")).exists();
    }

    @Test
    void installsNothingWhenAForeignManifestIsInTheWay() throws IOException {
        Files.createDirectories(project.resolve("docs/prefab"));
        Files.writeString(project.resolve("docs/prefab/guidance-manifest.txt"), "somebody else's file\n");

        var report = installer().install(project, GuidanceTarget.DEFAULTS);

        assertThat(report.written()).isEmpty();
        assertThat(report.skipped()).singleElement().satisfies(entry ->
                assertThat(entry).startsWith("docs/prefab/guidance-manifest.txt: exists but was not written by Prefab"));
        assertThat(Files.readString(project.resolve("docs/prefab/guidance-manifest.txt")))
                .isEqualTo("somebody else's file\n");
        assertThat(project.resolve("AGENTS.md")).doesNotExist();
    }

    @Test
    void ignoresManifestEntriesOutsideTheFilesPrefabManages() throws IOException {
        Files.writeString(project.resolve("CLAUDE.md"), "mine\n");
        Files.writeString(project.resolve("pom.xml"), "<project/>\n");
        Files.createDirectories(project.resolve("docs/prefab"));
        Files.writeString(project.resolve("docs/prefab/guidance-manifest.txt"), String.join("\n",
                AgentGuidanceInstaller.MANIFEST_HEADER, "version=0.0.1", "CLAUDE.md", "pom.xml",
                "docs/prefab/../../pom.xml", "/etc/passwd", "docs/prefab/old.md") + "\n");
        Files.writeString(project.resolve("docs/prefab/old.md"), "old\n");

        var report = installer().install(project, GuidanceTarget.DEFAULTS);

        assertThat(Files.readString(project.resolve("CLAUDE.md"))).isEqualTo("mine\n");
        assertThat(project.resolve("pom.xml")).exists();
        assertThat(report.removed()).containsExactly("docs/prefab/old.md");
        assertThat(report.skipped()).hasSize(4).allMatch(entry -> entry.contains("not a file Prefab manages"));
        assertThat(Files.readString(project.resolve("docs/prefab/guidance-manifest.txt")))
                .doesNotContain("CLAUDE.md").doesNotContain("pom.xml");
    }

    @Test
    void cursorFrontMatterIsValidYamlWithAQuotedDescription() throws IOException {
        installer().install(project, EnumSet.of(GuidanceTarget.CURSOR));

        assertThat(Files.readString(project.resolve(".cursor/rules/prefab.mdc")))
                .contains("description: \"Prefab application guidance: aggregates, events, generated code and task "
                        + "recipes\"\nalwaysApply: true\n");
    }

    @Test
    void installedPackagedGuidanceHasNoDeadLinksToBundledFiles() throws IOException {
        AgentGuidanceInstaller.packaged().install(project, EnumSet.allOf(GuidanceTarget.class));

        var bundle = GuidanceBundle.fromClasspath();
        var checked = 0;
        try (Stream<Path> files = Files.walk(project)) {
            for (var file : files.filter(path -> path.toString().endsWith(".md") || path.toString().endsWith(".mdc"))
                    .toList()) {
                var matcher = LINK.matcher(Files.readString(file));
                while (matcher.find()) {
                    var target = matcher.group(1);
                    if (target.contains("://") || target.startsWith("#")) {
                        continue;
                    }
                    var resolved = file.getParent().resolve(target.replaceFirst("#.*", "")).normalize();
                    var repositoryDocs = project.resolve("docs/prefab");
                    if (resolved.startsWith(repositoryDocs) || resolved.startsWith(project.resolve(".claude"))) {
                        // Links into docs/prefab were rewritten only when the bundle holds the target.
                        if (bundle.files().keySet().stream().anyMatch(path ->
                                AgentGuidanceInstaller.installPath(path).equals(relative(resolved)))) {
                            assertThat(resolved).as(relative(file) + " -> " + target).exists();
                            checked++;
                        }
                    }
                }
            }
        }
        assertThat(checked).isPositive();
        assertThat(Files.readString(project.resolve(".claude/rules/prefab.md")))
                .contains("target/prefab/agent-context.md");
    }

    private String relative(Path path) {
        return project.relativize(path).toString().replace('\\', '/');
    }

    private AgentGuidanceInstaller installer() {
        return new AgentGuidanceInstaller(GuidanceBundle.read(bundleDirectory));
    }
}
