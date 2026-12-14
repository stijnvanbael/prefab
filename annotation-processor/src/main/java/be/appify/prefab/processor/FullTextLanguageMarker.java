package be.appify.prefab.processor;

import be.appify.prefab.core.util.FullTextLanguages;
import java.io.IOException;
import java.io.UncheckedIOException;
import javax.annotation.processing.Filer;
import javax.tools.StandardLocation;

/**
 * Records the language the full-text indexes of a compilation were generated with, so that the runtime queries with the
 * same language without a second setting and can warn when an explicit property disagrees.
 */
final class FullTextLanguageMarker {
    /** Path of the marker in the class output; the runtime reads every copy of it from the classpath. */
    static final String PATH = "META-INF/prefab/full-text.properties";

    private boolean written;

    /**
     * Writes the marker once per compilation, as a {@link Filer} refuses to create the same resource twice.
     *
     * @param filer
     *         the filer of the compilation
     * @param language
     *         the language of the generated indexes
     */
    void writeOnce(Filer filer, String language) {
        if (written) {
            return;
        }
        written = true;
        // Written by hand rather than with Properties.store, which adds a timestamp and so breaks reproducible builds.
        try (var writer = filer.createResource(StandardLocation.CLASS_OUTPUT, "", PATH).openWriter()) {
            writer.write("""
                    # Written by the Prefab annotation processor from the option -A%s. It is the default language
                    # of full-text queries; the property %s overrides it and then has to equal it.
                    language=%s
                    """.formatted(FullTextLanguages.OPTION, FullTextLanguages.PROPERTY, language));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to write the Prefab full-text language marker " + PATH, e);
        }
    }
}
