package be.appify.prefab.thymeleaf;

/**
 * One choice of a select input.
 *
 * @param value the submitted value
 * @param label      the text shown for the choice
 * @param messageKey the message key for an enum label, or empty for a data value
 */
public record FormOption(String value, String label, String messageKey) {

    /** Compatibility constructor for choices that are not localized enum values. */
    public FormOption(String value, String label) {
        this(value, label, "");
    }
}
