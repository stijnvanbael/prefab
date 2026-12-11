package be.appify.prefab.processor.agent;

import be.appify.prefab.processor.PrefabContext;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.tools.StandardLocation;

/**
 * Writes a report next to the build output, in {@code target/prefab/}, so that people and agents find it without
 * browsing {@code target/classes}. Reports of test sources get the {@code -test} suffix.
 */
public final class TargetReportFile {
    /** Directory below {@code target/} that receives the files. */
    public static final String OUTPUT_DIRECTORY = "prefab";

    private static final String PROBE_RESOURCE = "prefab-report-probe";

    private TargetReportFile() {
    }

    /**
     * Writes a report. When the class output is not a file system location the report becomes a class output
     * resource instead.
     *
     * @param context  the processing context
     * @param baseName the file name without extension, such as {@code security-report}
     * @param markdown the content
     */
    public static void write(PrefabContext context, String baseName, String markdown) {
        var filer = context.processingEnvironment().getFiler();
        try {
            var probe = filer.getResource(StandardLocation.CLASS_OUTPUT, "", PROBE_RESOURCE).toUri();
            if ("file".equals(probe.getScheme())) {
                writeBelowTarget(Paths.get(probe), baseName, markdown);
                return;
            }
            try (var writer = filer.createResource(
                    StandardLocation.CLASS_OUTPUT, "", OUTPUT_DIRECTORY + "/" + baseName + ".md").openWriter()) {
                writer.write(markdown);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to write the Prefab report " + baseName + ".md", e);
        }
    }

    private static void writeBelowTarget(Path probe, String baseName, String markdown) throws IOException {
        var classesDirectory = probe.getParent();
        var suffix = classesDirectory.getFileName().toString().startsWith("test") ? "-test" : "";
        var directory = classesDirectory.getParent().resolve(OUTPUT_DIRECTORY);
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(baseName + suffix + ".md"), markdown, StandardCharsets.UTF_8);
    }
}
