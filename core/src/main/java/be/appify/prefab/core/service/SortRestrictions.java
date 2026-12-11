package be.appify.prefab.core.service;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import be.appify.prefab.core.problem.BadRequestException;
import java.util.Collection;
import org.springframework.data.domain.Pageable;

/**
 * Guards generated list operations against sorting by a property that clients must not be able to observe or that
 * does not exist.
 *
 * <p>The ordering of a result reveals information about the values it is ordered by, so a field that is omitted from
 * responses (see {@link be.appify.prefab.core.annotations.Omit}) cannot be a sort criterion either. The check lives in
 * the service layer, so it applies to every frontend that passes client-provided paging on to the service.</p>
 */
@GeneratedCodeSupport
public final class SortRestrictions {
    private SortRestrictions() {
    }

    /**
     * Rejects paging that sorts by a property outside the given sortable properties.
     *
     * <p>A nested property such as {@code address.city} is sortable when its first segment is listed.</p>
     *
     * @param pageable
     *         the paging requested by the client
     * @param sortableProperties
     *         the properties that may be used for sorting
     * @throws BadRequestException
     *         when the sort contains a property that is not sortable
     */
    public static void requireSortableBy(Pageable pageable, Collection<String> sortableProperties) {
        pageable.getSort().stream()
                .map(order -> order.getProperty())
                .filter(property -> !sortableProperties.contains(rootOf(property)))
                .findFirst()
                .ifPresent(property -> {
                    throw new BadRequestException("Sorting by '%s' is not supported".formatted(property));
                });
    }

    private static String rootOf(String property) {
        var separator = property.indexOf('.');
        return separator < 0 ? property : property.substring(0, separator);
    }
}
