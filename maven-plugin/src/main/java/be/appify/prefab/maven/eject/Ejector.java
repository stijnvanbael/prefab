package be.appify.prefab.maven.eject;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Turns a Prefab project into one that no longer needs the annotation processor: what the processor generated now lives
 * in the source tree, and the build no longer runs it.
 *
 * <p>An ejection does four things, in this order:
 * <ol>
 *   <li>moves the generated main and test sources into {@code src/main/java} and {@code src/test/java};</li>
 *   <li>copies the resources the processor wrote (Flyway and MongoDB migrations, the AsyncAPI document and the
 *   full-text language marker) into {@code src/main/resources};</li>
 *   <li>removes the annotations that only the processor reads from the sources of the project;</li>
 *   <li>removes the processors from the {@code pom.xml}.</li>
 * </ol>
 *
 * <p>A file that already exists with other content is never overwritten, and a second run finds nothing left to do.
 * A dry run reports the same changes without making them.
 */
public final class Ejector {
    private static final Pattern PROCESSOR_RESOURCE = Pattern.compile(
            "db/migration/V\\d+__generated\\.sql|mongo/migration/V\\d+__generated\\.js"
                    + "|META-INF/async-api/asyncapi\\.json|META-INF/prefab/full-text\\.properties");

    private final EjectLayout layout;
    private final AnnotationStripper stripper;
    private final boolean dryRun;

    /**
     * Creates an ejector.
     *
     * @param layout      the directories of the project
     * @param annotations loads the annotation types of the project, to tell the ones the runtime reads from the ones
     *                    only the processor reads
     * @param dryRun      whether to report the changes without making them
     */
    public Ejector(EjectLayout layout, ClassLoader annotations, boolean dryRun) {
        this(layout, AnnotationStripper.forPrefab(annotations), dryRun);
    }

    Ejector(EjectLayout layout, AnnotationStripper stripper, boolean dryRun) {
        this.layout = layout;
        this.stripper = stripper;
        this.dryRun = dryRun;
    }

    /**
     * Ejects the project.
     *
     * @param pom the {@code pom.xml} of the project
     * @return what was changed, or in a dry run what would be
     */
    public List<Change> eject(Path pom) {
        var files = new FileEjector(layout, dryRun);
        var changes = new ArrayList<Change>();
        changes.addAll(files.copy(layout.generatedSources(), layout.sourceDirectory(), Ejector::isJava, true));
        changes.addAll(files.copy(layout.generatedTestSources(), layout.testSourceDirectory(), Ejector::isJava, true));
        changes.addAll(files.copy(layout.prefabTestSources(), layout.testSourceDirectory(), Ejector::isJava, true));
        changes.addAll(files.copy(layout.compilerOutput(), layout.resourcesDirectory(), Ejector::isProcessorResource,
                false));
        changes.addAll(stripAnnotations());
        changes.addAll(cleanPom(pom));
        return List.copyOf(changes);
    }

    private List<Change> stripAnnotations() {
        return javaFiles(layout.sourceDirectory()).stream()
                .filter(Ejector::mentionsPrefab)
                .filter(file -> stripper.strip(file, !dryRun))
                .map(file -> new Change(Change.Kind.STRIPPED, layout.relative(file)))
                .toList();
    }

    private List<Change> cleanPom(Path pom) {
        var text = read(pom);
        var cleaned = PomCleaner.withoutProcessors(text);
        if (cleaned.equals(text)) {
            return List.of();
        }
        if (!dryRun) {
            write(pom, cleaned);
        }
        return List.of(new Change(Change.Kind.EDITED, layout.relative(pom)));
    }

    private static boolean isJava(Path relative) {
        return relative.getFileName().toString().endsWith(".java");
    }

    private static boolean isProcessorResource(Path relative) {
        return PROCESSOR_RESOURCE.matcher(relative.toString().replace('\\', '/')).matches();
    }

    private static boolean mentionsPrefab(Path file) {
        return read(file).contains("be.appify.prefab");
    }

    private static List<Path> javaFiles(Path directory) {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> walk = Files.walk(directory)) {
            return walk.filter(Files::isRegularFile).filter(Ejector::isJava).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + directory, e);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }

    private static void write(Path file, String content) {
        try {
            Files.writeString(file, content);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write " + file, e);
        }
    }
}
