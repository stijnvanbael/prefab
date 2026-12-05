package be.appify.prefab.apiboundary;

import be.appify.prefab.processor.PrefabProcessor;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The annotation-processor options table of {@code configuration.md} lists every option that {@link PrefabProcessor}
 * supports, so that the compatibility policy covers each of them and none is accepted without being documented.
 */
class ProcessorOptionsReferenceTest {
    private static final Path CONFIGURATION = Path.of("..").toAbsolutePath().normalize()
            .resolve("backlog/docs/configuration.md");
    private static final String SECTION = "## Annotation Processor Options";
    private static final Pattern OPTION_ROW = Pattern.compile("^\\| `(prefab\\.[^`]+)` \\|", Pattern.MULTILINE);
    private static final Pattern PLACEHOLDER = Pattern.compile("<[a-z]+>");

    @Test
    void everySupportedOptionIsDocumented() {
        var documented = documentedOptions();

        var missing = new PrefabProcessor().getSupportedOptions().stream()
                .filter(option -> documented.stream().noneMatch(pattern -> pattern.matcher(option).matches()))
                .sorted()
                .toList();

        assertThat(missing).as("annotation-processor options missing from configuration.md").isEmpty();
    }

    @Test
    void anOptionFamilyCoversEachOfItsMembers() {
        var documented = documentedOptions();

        assertThat(documented).anyMatch(pattern -> pattern.matcher("prefab.frontend.rest.default").matches())
                .noneMatch(pattern -> pattern.matcher("prefab.frontend.rest.extra.default").matches());
    }

    /** Returns the documented options as patterns; a {@code <placeholder>} stands for one segment of the name. */
    private static List<Pattern> documentedOptions() {
        return OPTION_ROW.matcher(optionsSection()).results()
                .map(match -> asPattern(match.group(1)))
                .toList();
    }

    private static Pattern asPattern(String option) {
        var pattern = new StringBuilder();
        var placeholders = PLACEHOLDER.matcher(option);
        var start = 0;
        while (placeholders.find()) {
            pattern.append(Pattern.quote(option.substring(start, placeholders.start()))).append("[A-Za-z0-9_$-]+");
            start = placeholders.end();
        }
        return Pattern.compile(pattern.append(Pattern.quote(option.substring(start))).toString());
    }

    private static String optionsSection() {
        var text = read();
        var start = text.indexOf(SECTION);
        assertThat(start).as("configuration.md has a section '%s'", SECTION).isNotNegative();
        var end = text.indexOf("\n---", start);
        return end < 0 ? text.substring(start) : text.substring(start, end);
    }

    private static String read() {
        try {
            return Files.readString(CONFIGURATION);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + CONFIGURATION, e);
        }
    }
}
