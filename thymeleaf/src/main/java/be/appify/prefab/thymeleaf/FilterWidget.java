package be.appify.prefab.thymeleaf;

/** The input a list screen offers for a filter. */
public enum FilterWidget {
    /** Free text. */
    TEXT("text"),
    /** A search box for full-text filters. */
    SEARCH("search"),
    /** A number. */
    NUMBER("number"),
    /** A date. */
    DATE("date"),
    /** A local date and time. */
    DATE_TIME("datetime-local"),
    /** Any, yes or no. */
    BOOLEAN("select"),
    /** One of a fixed set of values, such as the values of an enum. */
    SELECT("select");

    private final String inputType;

    FilterWidget(String inputType) {
        this.inputType = inputType;
    }

    /**
     * The HTML {@code type} of the input, or {@code select} for a drop-down.
     *
     * @return the input type
     */
    public String inputType() {
        return inputType;
    }

    /**
     * Whether the filter is a drop-down.
     *
     * @return {@code true} for {@link #BOOLEAN} and {@link #SELECT}
     */
    public boolean dropDown() {
        return this == BOOLEAN || this == SELECT;
    }
}
