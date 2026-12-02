package be.appify.prefab.maven;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Installs the Prefab guidance for AI coding agents into an application project.
 *
 * <p>The installer only ever touches files Prefab owns:
 * <ul>
 *   <li>{@code docs/prefab/}: the cheat sheet, task recipes, reference docs and the example sources the recipes link
 *       to, recorded in {@code docs/prefab/guidance-manifest.txt};</li>
 *   <li>one instruction file per requested agent that loads the cheat sheet automatically (for example
 *       {@code .claude/rules/prefab.md});</li>
 *   <li>with {@link GuidanceTarget#AGENTS}, a block between two markers in {@code AGENTS.md}. Everything outside the
 *       markers is the developer's and is left exactly as it was.</li>
 * </ul>
 * A file that exists but was not installed earlier is never overwritten, and nothing is read, written or deleted
 * through a symbolic link; both are reported as skipped. A manifest that Prefab did not write stops the installation
 * before anything changes. Running the
 * installer again with a newer plugin version updates what an older run installed and removes files the newer version
 * no longer ships.
 */
public final class AgentGuidanceInstaller {
    static final String DOCS_DIRECTORY = "docs/prefab/";
    static final String MANIFEST = DOCS_DIRECTORY + "guidance-manifest.txt";
    static final String CLAUDE_FILE = ".claude/rules/prefab.md";
    static final String COPILOT_FILE = ".github/instructions/prefab.instructions.md";
    static final String CURSOR_FILE = ".cursor/rules/prefab.mdc";
    static final String AGENTS_FILE = "AGENTS.md";
    static final String MANIFEST_HEADER =
            "# Written by prefab-maven-plugin. Lists the files it manages in this project; do not edit.";
    private static final Set<String> INSTRUCTION_FILES = Set.of(CLAUDE_FILE, COPILOT_FILE, CURSOR_FILE);
    static final String BLOCK_BEGIN = "<!-- prefab-agent-guidance:begin -->";
    static final String BLOCK_END = "<!-- prefab-agent-guidance:end -->";
    private static final String OWNER_MARKER = "prefab-agent-guidance: generated";
    private static final String CHEAT_SHEET = "backlog/docs/agent-cheat-sheet.md";
    private static final String RECIPE_INDEX = "backlog/docs/recipes/index.md";
    private static final String REPOSITORY_DOCS = "backlog/docs/";
    private static final String VERSION_PREFIX = "version=";
    private static final String SYMLINK_REASON = "is, or lies behind, a symbolic link; Prefab does not write through links";

    private final GuidanceBundle bundle;
    private final LinkRebaser links;

    /**
     * Creates an installer for a bundle.
     *
     * @param bundle the guidance to install
     */
    public AgentGuidanceInstaller(GuidanceBundle bundle) {
        this.bundle = bundle;
        this.links = new LinkRebaser(bundle, AgentGuidanceInstaller::installPath);
    }

    /**
     * Installs the guidance bundled with this plugin.
     *
     * @return an installer for the packaged bundle
     */
    public static AgentGuidanceInstaller packaged() {
        return new AgentGuidanceInstaller(GuidanceBundle.fromClasspath());
    }

    /**
     * Installs or updates the guidance in a project.
     *
     * @param project the project's root directory
     * @param targets the agents to prepare; the docs under {@code docs/prefab/} are always installed
     * @return what was written, left alone, removed or skipped
     */
    public InstallReport install(Path project, Set<GuidanceTarget> targets) {
        var root = project.toAbsolutePath().normalize();
        var outcome = new Outcome();
        var manifest = readManifest(root, outcome);
        if (manifest.isEmpty()) {
            return report(outcome);
        }
        var previous = manifest.get();
        var managed = new LinkedHashSet<String>();

        for (var file : plannedFiles(targets).entrySet()) {
            if (write(root, file.getKey(), file.getValue(), previous, outcome)) {
                managed.add(file.getKey());
            }
        }
        if (targets.contains(GuidanceTarget.AGENTS)) {
            upsertAgentsBlock(root, outcome);
        } else {
            removeAgentsBlock(root, outcome);
        }
        for (var path : previous) {
            if (!managed.contains(path)) {
                remove(root, path, outcome);
            }
        }
        writeManifest(root, managed);
        return report(outcome);
    }

    private InstallReport report(Outcome outcome) {
        return new InstallReport(bundle.version(), outcome.written, outcome.unchanged, outcome.removed, outcome.skipped);
    }

    private Map<String, String> plannedFiles(Set<GuidanceTarget> targets) {
        var files = new LinkedHashMap<String, String>();
        for (var file : bundle.files().entrySet()) {
            var path = installPath(file.getKey());
            var content = new String(file.getValue(), StandardCharsets.UTF_8);
            files.put(path, file.getKey().endsWith(".md") ? links.rebase(content, file.getKey(), path) : content);
        }
        for (var target : targets) {
            switch (target) {
                case CLAUDE -> files.put(CLAUDE_FILE, instructions(CLAUDE_FILE, ""));
                case COPILOT -> files.put(COPILOT_FILE, instructions(COPILOT_FILE, "---\napplyTo: \"**\"\n---\n\n"));
                case CURSOR -> files.put(CURSOR_FILE, instructions(CURSOR_FILE, """
                        ---
                        description: "Prefab application guidance: aggregates, events, generated code and task recipes"
                        alwaysApply: true
                        ---

                        """));
                case AGENTS -> {
                    // A block inside the developer's own AGENTS.md, handled separately.
                }
            }
        }
        return files;
    }

    private String instructions(String destination, String frontMatter) {
        var header = "<!-- " + OWNER_MARKER + " by prefab-maven-plugin " + bundle.version()
                + ". Do not edit: run mvn be.appify.prefab:prefab-maven-plugin:" + bundle.version()
                + ":install-agent-guidance with the new version to update. Project rules go in your own files. -->";
        var cheatSheet = links.rebase(required(CHEAT_SHEET), CHEAT_SHEET, destination);
        var recipeIndex = links.rebase(required(RECIPE_INDEX), RECIPE_INDEX, destination);
        return frontMatter + header + "\n\n" + cheatSheet.strip() + "\n\n" + recipeIndex.strip() + "\n";
    }

    private String required(String path) {
        return bundle.text(path).orElseThrow(() -> new IllegalStateException("The guidance bundle lacks " + path));
    }

    private boolean write(Path root, String path, String content, Set<String> previous, Outcome outcome) {
        var file = root.resolve(path);
        if (throughSymlink(root, file)) {
            outcome.skipped.add(path + ": " + SYMLINK_REASON);
            return false;
        }
        try {
            if (Files.exists(file)) {
                var existing = Files.readString(file, StandardCharsets.UTF_8);
                if (existing.equals(content)) {
                    outcome.unchanged.add(path);
                    return true;
                }
                if (!previous.contains(path) && !existing.contains(OWNER_MARKER)) {
                    outcome.skipped.add(path + ": exists and was not installed by Prefab; move or delete it to let "
                            + "the plugin install its own copy");
                    return false;
                }
            }
            Files.createDirectories(file.getParent());
            Files.writeString(file, content, StandardCharsets.UTF_8);
            outcome.written.add(path);
            return true;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write " + file, e);
        }
    }

    private void upsertAgentsBlock(Path root, Outcome outcome) {
        var file = root.resolve(AGENTS_FILE);
        if (throughSymlink(root, file)) {
            outcome.skipped.add(AGENTS_FILE + ": " + SYMLINK_REASON);
            return;
        }
        var block = agentsBlock();
        try {
            var existing = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : null;
            var updated = existing == null ? block + "\n" : replaceBlock(existing, block);
            if (updated == null) {
                outcome.skipped.add(AGENTS_FILE + ": its Prefab markers are incomplete or repeated; fix or remove "
                        + BLOCK_BEGIN + " and " + BLOCK_END + " by hand");
            } else if (updated.equals(existing)) {
                outcome.unchanged.add(AGENTS_FILE);
            } else {
                Files.writeString(file, updated, StandardCharsets.UTF_8);
                outcome.written.add(AGENTS_FILE);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot update " + file, e);
        }
    }

    /** Returns the text with the Prefab block replaced or appended, or {@code null} when the markers are damaged. */
    private static String replaceBlock(String text, String block) {
        var begin = text.indexOf(BLOCK_BEGIN);
        var end = text.indexOf(BLOCK_END);
        if (begin < 0 && end < 0) {
            var separator = text.isEmpty() || text.endsWith("\n\n") ? "" : text.endsWith("\n") ? "\n" : "\n\n";
            return text + separator + block + "\n";
        }
        if (begin < 0 || end < begin || text.indexOf(BLOCK_BEGIN, begin + 1) >= 0
                || text.indexOf(BLOCK_END, end + 1) >= 0) {
            return null;
        }
        return text.substring(0, begin) + block + text.substring(end + BLOCK_END.length());
    }

    private void removeAgentsBlock(Path root, Outcome outcome) {
        var file = root.resolve(AGENTS_FILE);
        if (throughSymlink(root, file) || !Files.isRegularFile(file)) {
            return;
        }
        try {
            var text = Files.readString(file, StandardCharsets.UTF_8);
            var begin = text.indexOf(BLOCK_BEGIN);
            var end = text.indexOf(BLOCK_END);
            if (begin < 0 || end < begin || text.indexOf(BLOCK_BEGIN, begin + 1) >= 0
                    || text.indexOf(BLOCK_END, end + 1) >= 0) {
                return;
            }
            var before = text.substring(0, begin);
            var after = text.substring(end + BLOCK_END.length());
            after = after.startsWith("\n") ? after.substring(1) : after;
            if (after.isEmpty() && before.endsWith("\n\n")) {
                before = before.substring(0, before.length() - 1);
            }
            var remaining = before + after;
            if (remaining.isBlank()) {
                Files.delete(file);
            } else {
                Files.writeString(file, remaining, StandardCharsets.UTF_8);
            }
            outcome.removed.add(AGENTS_FILE + " (Prefab block)");
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot update " + file, e);
        }
    }

    private String agentsBlock() {
        return BLOCK_BEGIN + "\n"
                + "<!-- Managed by prefab-maven-plugin " + bundle.version() + ". Edit outside these markers; "
                + "rerun install-agent-guidance to update. -->\n"
                + "## Prefab\n\n"
                + "Prefab generates most of this application's code from annotated Java records. The guidance in "
                + "`docs/prefab/` describes Prefab " + bundle.version() + " and is generated: do not edit it.\n\n"
                + "- Before changing aggregates, events, endpoints or tests, read `docs/prefab/agent-cheat-sheet.md`.\n"
                + "- Then open only the matching recipe from `docs/prefab/recipes/index.md`.\n"
                + "- After a compile, `target/prefab/agent-context.md` lists this project's aggregates, endpoints, "
                + "events, tables and test helpers; read it instead of browsing generated sources.\n"
                + BLOCK_END;
    }

    private void remove(Path root, String path, Outcome outcome) {
        var file = root.resolve(path).normalize();
        if (throughSymlink(root, file)) {
            outcome.skipped.add(path + ": " + SYMLINK_REASON);
            return;
        }
        try {
            if (Files.isRegularFile(file)) {
                Files.delete(file);
                outcome.removed.add(path);
                pruneEmptyDirectories(root, file.getParent());
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot remove " + file, e);
        }
    }

    private static void pruneEmptyDirectories(Path root, Path directory) throws IOException {
        var current = directory;
        while (current != null && !current.equals(root) && current.startsWith(root) && isEmpty(current)) {
            Files.delete(current);
            current = current.getParent();
        }
    }

    private static boolean isEmpty(Path directory) throws IOException {
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.findAny().isEmpty();
        }
    }

    /**
     * Reads the manifest of an earlier installation.
     *
     * @return the managed paths (none for a first installation), or empty when a manifest exists that Prefab did not
     *         write, in which case the reason is added to the outcome and nothing may be installed
     */
    private static Optional<Set<String>> readManifest(Path root, Outcome outcome) {
        var manifest = root.resolve(MANIFEST);
        if (throughSymlink(root, manifest)) {
            outcome.skipped.add(MANIFEST + ": " + SYMLINK_REASON + "; nothing was installed");
            return Optional.empty();
        }
        if (!Files.exists(manifest)) {
            return Optional.of(Set.of());
        }
        try {
            var lines = Files.readAllLines(manifest, StandardCharsets.UTF_8);
            if (lines.isEmpty() || !lines.getFirst().equals(MANIFEST_HEADER)) {
                outcome.skipped.add(MANIFEST + ": exists but was not written by Prefab; nothing was installed. "
                        + "Move or delete it to install the guidance");
                return Optional.empty();
            }
            var paths = new LinkedHashSet<String>();
            for (var line : lines.subList(1, lines.size())) {
                var path = line.strip();
                if (path.isEmpty() || path.startsWith(VERSION_PREFIX)) {
                    continue;
                }
                if (isManagedPath(path)) {
                    paths.add(path);
                } else {
                    outcome.skipped.add(path + ": listed in the manifest but not a file Prefab manages; ignored");
                }
            }
            return Optional.of(paths);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + manifest, e);
        }
    }

    /** Only canonical paths below {@code docs/prefab/} and the instruction files Prefab writes may be managed. */
    private static boolean isManagedPath(String path) {
        if (INSTRUCTION_FILES.contains(path)) {
            return true;
        }
        if (!path.startsWith(DOCS_DIRECTORY) || path.equals(MANIFEST)) {
            return false;
        }
        return Arrays.stream(path.split("/", -1))
                .noneMatch(segment -> segment.isEmpty() || segment.equals(".") || segment.equals("..")
                        || segment.contains("\\"));
    }

    private static boolean throughSymlink(Path root, Path file) {
        var current = root;
        for (var segment : root.relativize(file.normalize())) {
            current = current.resolve(segment);
            if (Files.isSymbolicLink(current)) {
                return true;
            }
        }
        return false;
    }

    private void writeManifest(Path root, Set<String> managed) {
        var lines = new ArrayList<String>(List.of(MANIFEST_HEADER, VERSION_PREFIX + bundle.version()));
        lines.addAll(managed);
        var manifest = root.resolve(MANIFEST);
        try {
            Files.createDirectories(manifest.getParent());
            Files.writeString(manifest, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write " + manifest, e);
        }
    }

    /** Where a bundled repository file lives in an application project. */
    static String installPath(String repositoryPath) {
        return repositoryPath.startsWith(REPOSITORY_DOCS)
                ? DOCS_DIRECTORY + repositoryPath.substring(REPOSITORY_DOCS.length())
                : DOCS_DIRECTORY + "sources/" + repositoryPath;
    }

    private static final class Outcome {
        final List<String> written = new ArrayList<>();
        final List<String> unchanged = new ArrayList<>();
        final List<String> removed = new ArrayList<>();
        final List<String> skipped = new ArrayList<>();
    }
}
