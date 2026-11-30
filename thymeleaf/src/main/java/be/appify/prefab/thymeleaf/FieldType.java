package be.appify.prefab.thymeleaf;

import java.util.Locale;

/** How the shared templates present a field of a screen. */
public enum FieldType {
    /** Plain text. */
    TEXT,
    /** A number; right aligned in tables. */
    NUMBER,
    /** A yes/no value. */
    BOOLEAN,
    /** A date, time or timestamp. */
    DATE_TIME,
    /** A value of an enum. */
    ENUM,
    /** A {@code Reference} to another aggregate; links to its detail screen when it has one. */
    REFERENCE,
    /** A binary file; links to its download when the aggregate has a {@code @Download} for it. */
    BINARY,
    /** Any other value, rendered with its string form. */
    OBJECT;

    /**
     * The logical name of the widget that renders the type: {@code prefab/widgets/<widget>}.
     *
     * @return the widget name
     */
    public String widget() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
