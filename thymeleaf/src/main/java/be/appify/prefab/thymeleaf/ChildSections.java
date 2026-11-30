package be.appify.prefab.thymeleaf;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Collects the child sections of a parent's detail screen from the generated screen controllers of its children.
 */
public class ChildSections {
    private static final Logger log = LoggerFactory.getLogger(ChildSections.class);

    private final Supplier<List<ChildSectionProvider>> providers;

    /**
     * Creates the registry.
     *
     * @param providers the generated screen controllers of all child aggregates. They are asked on first use, not at
     *                  construction, because a child aggregate can itself be the parent of another screen and would
     *                  otherwise depend on itself
     */
    public ChildSections(Supplier<List<ChildSectionProvider>> providers) {
        this.providers = providers;
    }

    /**
     * Lists the children of a parent that the current user may see. A child list the user is not allowed to read is
     * left out instead of failing the parent's page.
     *
     * @param parentType the fully qualified name of the parent aggregate
     * @param parentId   the id of the parent
     * @return one section per child type, in a stable order
     */
    public List<ChildSection> sectionsOf(String parentType, String parentId) {
        return providers.get().stream()
                .filter(provider -> provider.parentType().equals(parentType))
                .map(provider -> sectionOf(provider, parentId))
                .flatMap(Optional::stream)
                .sorted(Comparator.comparing(section -> section.list().title()))
                .toList();
    }

    private static Optional<ChildSection> sectionOf(ChildSectionProvider provider, String parentId) {
        try {
            return provider.section(parentId);
        } catch (RuntimeException e) {
            if (SecurityExceptions.isAccessDenied(e)) {
                log.debug("Child list {} is not visible to the current user", provider.getClass().getSimpleName());
                return Optional.empty();
            }
            throw e;
        }
    }
}
