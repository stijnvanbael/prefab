package be.appify.prefab.thymeleaf;

import java.util.Locale;

/** How the shared templates offer a field of a form for input. */
public enum InputKind {
    /** A single line of text. */
    TEXT,
    /** A number. */
    NUMBER,
    /** A yes/no choice, as a checkbox. */
    BOOLEAN,
    /** A date. */
    DATE,
    /** A time of day. */
    TIME,
    /** A date and time. */
    DATE_TIME,
    /** One of the values of an enum, as a select. */
    ENUM,
    /** A {@code Reference} to another aggregate, as a select of the aggregates the user may see. */
    REFERENCE,
    /** A file upload. */
    BINARY,
    /** A nested record: its fields are shown together. */
    GROUP,
    /** A list of values or of nested records, one row per element. */
    LIST;

    /**
     * The logical name of the template that renders the input: {@code prefab/inputs/<input>}.
     *
     * @return the input name
     */
    public String input() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
