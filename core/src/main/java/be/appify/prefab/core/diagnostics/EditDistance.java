package be.appify.prefab.core.diagnostics;

/** The Levenshtein distance, used to suggest the property an application probably meant. */
final class EditDistance {

    private EditDistance() {
    }

    /**
     * Counts the single-character insertions, deletions and substitutions that turn one text into the other.
     *
     * @param from the first text
     * @param to   the second text
     * @return the number of edits
     */
    static int between(String from, String to) {
        var previous = new int[to.length() + 1];
        var current = new int[to.length() + 1];
        for (var j = 0; j <= to.length(); j++) {
            previous[j] = j;
        }
        for (var i = 1; i <= from.length(); i++) {
            current[0] = i;
            for (var j = 1; j <= to.length(); j++) {
                var substitution = previous[j - 1] + (from.charAt(i - 1) == to.charAt(j - 1) ? 0 : 1);
                current[j] = Math.min(substitution, Math.min(previous[j] + 1, current[j - 1] + 1));
            }
            var swap = previous;
            previous = current;
            current = swap;
        }
        return previous[to.length()];
    }
}
