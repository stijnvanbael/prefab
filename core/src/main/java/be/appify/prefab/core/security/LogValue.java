package be.appify.prefab.core.security;

/**
 * Makes a value safe to write to a log line: no control characters that could forge a line, and a bounded length.
 */
final class LogValue {
    private static final int MAX_LENGTH = 64;

    private LogValue() {
    }

    /**
     * Cleans a value.
     *
     * @param value
     *         the value, possibly {@code null}
     * @return the value with every control character replaced by a question mark and cut to 64 characters
     */
    static String clean(String value) {
        if (value == null) {
            return "";
        }
        var builder = new StringBuilder(Math.min(value.length(), MAX_LENGTH));
        value.codePoints()
                .limit(MAX_LENGTH)
                .forEach(codePoint -> builder.appendCodePoint(isControl(codePoint) ? '?' : codePoint));
        return builder.toString();
    }

    private static boolean isControl(int codePoint) {
        return Character.isISOControl(codePoint)
                || Character.getType(codePoint) == Character.LINE_SEPARATOR
                || Character.getType(codePoint) == Character.PARAGRAPH_SEPARATOR
                || Character.getType(codePoint) == Character.FORMAT;
    }
}
