package be.appify.prefab.core.service;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import be.appify.prefab.core.problem.BadRequestException;

/**
 * Bounds the size of the text a caller sends to a generated search, filter or autocomplete operation.
 *
 * <p>The cost of a text search grows with the text: a type-ahead search builds a regular expression with one part per
 * word or letter, and a full-text query parses and ranks every term. Without a bound, one request with a very long
 * text costs the database far more than a normal request. The limit lives in the service, so it holds for every
 * frontend and for code that calls the service directly. It is the {@code prefab.input.max-search-length} property.
 * Spring bounds the size of a request as a whole, not of one parameter.</p>
 */
@GeneratedCodeSupport
public final class InputLimits {
    private final int maxSearchLength;

    /**
     * Creates the limits.
     *
     * @param maxSearchLength
     *         the largest number of characters of a search or filter text; at least 1
     * @throws IllegalArgumentException
     *         when the maximum is smaller than 1
     */
    public InputLimits(int maxSearchLength) {
        if (maxSearchLength < 1) {
            throw new IllegalArgumentException(
                    "prefab.input.max-search-length must be at least 1 but was %d".formatted(maxSearchLength));
        }
        this.maxSearchLength = maxSearchLength;
    }

    /**
     * Rejects a search or filter text that is too long. An absent text is fine.
     *
     * @param name
     *         the name of the parameter, used in the message
     * @param text
     *         the text sent by the caller, may be {@code null}
     * @throws BadRequestException
     *         when the text is longer than the maximum
     */
    public void requireSearchText(String name, String text) {
        if (text != null && text.length() > maxSearchLength) {
            throw new BadRequestException("'%s' is longer than the maximum of %d characters"
                    .formatted(name, maxSearchLength));
        }
    }
}
