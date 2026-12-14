package be.appify.prefab.processor.error;

import be.appify.prefab.core.api.PrefabInternal;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import org.apache.commons.text.similarity.LevenshteinDistance;

/**
 * Helps the author of an annotation that names something that does not exist, by pointing at the intended name.
 *
 * <p>Candidates are ranked by edit distance. A candidate that differs only in case, or that starts with the unknown
 * name or the other way around (such as {@code customer} for {@code customerId}), counts as one edit away. When no
 * candidate is close, the valid names are listed, provided there are few of them. The suggestion is only ever text in a
 * diagnostic: the processor never applies it.
 */
@PrefabInternal
public final class NameSuggestions {
    /** The most valid names that are listed when none is close; a longer list hides more than it helps. */
    static final int MAX_LISTED = 8;

    private static final int MIN_PREFIX_LENGTH = 3;
    private static final LevenshteinDistance DISTANCE = LevenshteinDistance.getDefaultInstance();

    private NameSuggestions() {
    }

    /**
     * Finds the candidate that the author most likely meant.
     *
     * @param unknown    the name that does not exist
     * @param candidates the names that do
     * @return the closest candidate, or empty when none is close enough to be a likely slip
     */
    public static Optional<String> closest(String unknown, Collection<String> candidates) {
        var wanted = unknown.toLowerCase(Locale.ROOT);
        var tolerance = Math.max(2, wanted.length() / 3);
        return distinct(candidates).stream()
                .filter(candidate -> !candidate.equals(unknown))
                .map(candidate -> new Ranked(candidate, distance(wanted, candidate.toLowerCase(Locale.ROOT))))
                .filter(ranked -> ranked.distance() <= tolerance)
                .min(Comparator.comparingInt(Ranked::distance).thenComparing(Ranked::name))
                .map(Ranked::name);
    }

    /**
     * Writes the sentence that helps the author to correct a name.
     *
     * @param unknown    the name that does not exist
     * @param candidates the names that do
     * @return {@code Did you mean 'x'?}, or the list of valid names when there are few and none is close, or an empty
     *         text when there is nothing useful to say
     */
    public static String hint(String unknown, Collection<String> candidates) {
        var closest = closest(unknown, candidates);
        if (closest.isPresent()) {
            return "Did you mean '%s'?".formatted(closest.get());
        }
        var valid = distinct(candidates);
        if (valid.isEmpty() || valid.size() > MAX_LISTED) {
            return "";
        }
        return "Valid names: %s.".formatted(valid.stream().map("'%s'"::formatted).collect(Collectors.joining(", ")));
    }

    /**
     * Appends the hint to a diagnostic, on the same line.
     *
     * @param message    the diagnostic that reports the unknown name
     * @param unknown    the name that does not exist
     * @param candidates the names that do
     * @return the message, followed by the hint when there is one
     */
    public static String withHint(String message, String unknown, Collection<String> candidates) {
        var hint = hint(unknown, candidates);
        return hint.isEmpty() ? message : message + " " + hint;
    }

    private static LinkedHashSet<String> distinct(Collection<String> candidates) {
        return new LinkedHashSet<>(candidates);
    }

    private static int distance(String wanted, String candidate) {
        var edits = DISTANCE.apply(wanted, candidate);
        return isPrefixRelated(wanted, candidate) ? Math.min(edits, 1) : edits;
    }

    private static boolean isPrefixRelated(String wanted, String candidate) {
        var shorter = wanted.length() <= candidate.length() ? wanted : candidate;
        var longer = shorter == wanted ? candidate : wanted;
        return shorter.length() >= MIN_PREFIX_LENGTH && longer.startsWith(shorter);
    }

    private record Ranked(String name, int distance) {
    }
}
