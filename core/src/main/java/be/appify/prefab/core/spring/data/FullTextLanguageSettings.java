package be.appify.prefab.core.spring.data;

import be.appify.prefab.core.util.FullTextLanguages;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import org.springframework.core.env.Environment;

/**
 * The default full-text language of an application, resolved from the language its indexes were generated with and the
 * optional property {@value FullTextLanguages#PROPERTY}.
 *
 * <p>The annotation processor records the language of the generated indexes (compiler option
 * {@value FullTextLanguages#OPTION}) in {@value #RESOURCE}. That language is the default of the queries, so an
 * application only has to configure the compiler option. An explicit property still wins, but a value that differs from
 * the language of the indexes makes queries ignore them, which is why {@link #mismatch()} reports it.</p>
 *
 * @param generated
 *         the language the indexes were generated with, empty when the code has no full-text indexes
 * @param configured
 *         the value of the property, empty when it is not set
 */
public record FullTextLanguageSettings(Optional<String> generated, Optional<String> configured) {
    /** The resource the annotation processor writes to the class output of a compilation with full-text indexes. */
    public static final String RESOURCE = "META-INF/prefab/full-text.properties";

    private static final String LANGUAGE_KEY = "language";

    /**
     * Resolves the settings of an application.
     *
     * @param environment
     *         the environment holding the property
     * @param classLoader
     *         the class loader of the application, searched for every copy of the generated resource
     * @return the settings
     */
    public static FullTextLanguageSettings of(Environment environment, ClassLoader classLoader) {
        var configured = Optional.ofNullable(environment.getProperty(FullTextLanguages.PROPERTY))
                .map(String::strip)
                .filter(value -> !value.isEmpty());
        return new FullTextLanguageSettings(generatedLanguage(classLoader), configured);
    }

    /**
     * The language of full-text queries without an explicit language: the property, else the language of the generated
     * indexes, else {@value FullTextLanguages#NEUTRAL}.
     *
     * @return the default language
     */
    public String language() {
        return configured.or(() -> generated).orElse(FullTextLanguages.NEUTRAL);
    }

    /**
     * The explicit property value that differs from the language of the generated indexes.
     *
     * @return the configured language, empty when there is no conflict
     */
    public Optional<String> mismatch() {
        return configured.filter(value -> generated.isPresent() && !value.equalsIgnoreCase(generated.get()));
    }

    private static Optional<String> generatedLanguage(ClassLoader classLoader) {
        var languages = new LinkedHashSet<String>();
        try {
            for (var resource : Collections.list(classLoader.getResources(RESOURCE))) {
                try (var input = resource.openStream()) {
                    var properties = new Properties();
                    properties.load(input);
                    Optional.ofNullable(properties.getProperty(LANGUAGE_KEY))
                            .map(String::strip)
                            .filter(value -> !value.isEmpty())
                            .map(value -> value.toLowerCase(Locale.ROOT))
                            .ifPresent(languages::add);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read the generated full-text language " + RESOURCE, e);
        }
        // Several modules generated indexes with different languages: no single default fits them all.
        return languages.size() == 1 ? languages.stream().findFirst() : Optional.empty();
    }
}
