package be.appify.prefab.thymeleaf;

/**
 * One choice of a select input.
 *
 * @param value the submitted value
 * @param label the text shown for the choice
 */
public record FormOption(String value, String label) {
}
