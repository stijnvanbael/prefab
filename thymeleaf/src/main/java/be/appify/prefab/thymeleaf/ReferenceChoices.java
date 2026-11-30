package be.appify.prefab.thymeleaf;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Collects the choices of a reference input from the generated screen controllers of the referenced aggregates.
 */
public class ReferenceChoices {
    /** The most choices a select offers; a longer list is cut off instead of loading the whole table. */
    public static final int LIMIT = 200;

    private static final Logger log = LoggerFactory.getLogger(ReferenceChoices.class);

    private final Supplier<List<ReferenceChoiceProvider>> providers;

    /**
     * Creates the registry.
     *
     * @param providers the generated screen controllers of all aggregates. They are asked on first use, not at
     *                  construction, because an aggregate can refer to itself
     */
    public ReferenceChoices(Supplier<List<ReferenceChoiceProvider>> providers) {
        this.providers = providers;
    }

    /**
     * The aggregates a reference can point at, as far as the current user may list them.
     *
     * @param targetType the fully qualified name of the referenced aggregate
     * @return the choices; empty when the aggregate has no list screen or the user may not list it, in which case the
     *         form asks for the id instead
     */
    public Optional<List<FormOption>> of(String targetType) {
        return providers.get().stream()
                .filter(provider -> provider.targetType().equals(targetType))
                .findFirst()
                .flatMap(ReferenceChoices::choicesOf);
    }

    private static Optional<List<FormOption>> choicesOf(ReferenceChoiceProvider provider) {
        try {
            return Optional.of(provider.choices(LIMIT));
        } catch (RuntimeException e) {
            if (SecurityExceptions.isAccessDenied(e)) {
                log.debug("Choices of {} are not visible to the current user", provider.targetType());
                return Optional.empty();
            }
            throw e;
        }
    }
}
