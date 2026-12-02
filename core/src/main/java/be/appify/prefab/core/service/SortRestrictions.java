package be.appify.prefab.core.service;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import be.appify.prefab.core.problem.BadRequestException;
import java.util.Collection;
import org.springframework.data.domain.Pageable;

/**
 * Guards generated list operations against sorting by a property that clients must not be able to observe.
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
     * Rejects paging that sorts by one of the given properties.
     *
     * @param pageable
     *         the paging requested by the client
     * @param restrictedProperties
     *         the properties that may not be used for sorting
     * @throws BadRequestException
     *         when the sort contains a restricted property
     */
    public static void rejectSortBy(Pageable pageable, Collection<String> restrictedProperties) {
        pageable.getSort().stream()
                .map(order -> order.getProperty())
                .filter(restrictedProperties::contains)
                .findFirst()
                .ifPresent(property -> {
                    throw new BadRequestException("Sorting by '%s' is not supported".formatted(property));
                });
    }
}
