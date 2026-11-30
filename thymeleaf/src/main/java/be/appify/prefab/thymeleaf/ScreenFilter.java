package be.appify.prefab.thymeleaf;

import be.appify.prefab.core.annotations.rest.Filter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * A filter input of a list screen. Every {@link Filter.Operator} is offered as an input of its own, named like the
 * query parameter of the generated service, so that the state of the filters stays in the URL.
 *
 * @param name     the query parameter
 * @param label    the readable name of the filtered field
 * @param operator how the value is compared with the field
 * @param hint     the operator in words, such as {@code at least}
 * @param widget   the input
 * @param value    the value of the current request; empty when the filter is not set
 * @param options  the values of a drop-down; empty for other inputs
 */
public record ScreenFilter(
        String name,
        String label,
        Filter.Operator operator,
        String hint,
        FilterWidget widget,
        String value,
        List<String> options
) {

    private static final List<String> RANGE_SUFFIXES =
            List.of("GreaterThanOrEqual", "LessThanOrEqual", "GreaterThan", "LessThan");

    /** Copies the options so that the record stays immutable. */
    public ScreenFilter {
        options = List.copyOf(options);
    }

    /**
     * Declares a filter; {@link ListScreen} fills the value of the current request.
     *
     * @param name     the query parameter
     * @param operator how the value is compared with the field
     * @param widget   the input
     * @return the filter
     */
    public static ScreenFilter of(String name, Filter.Operator operator, FilterWidget widget) {
        return new ScreenFilter(name, Screens.humanize(fieldOf(name)), operator, hintOf(operator), widget, "", List.of());
    }

    /**
     * Offers a fixed set of values.
     *
     * @param values the selectable values
     * @return the filter with those options
     */
    public ScreenFilter withOptions(List<String> values) {
        return new ScreenFilter(name, label, operator, hint, widget, value, values);
    }

    /**
     * Offers the constants of an enum.
     *
     * @param type the enum
     * @return the filter with one option per constant
     */
    public ScreenFilter withOptions(Class<? extends Enum<?>> type) {
        return withOptions(Stream.of(type.getEnumConstants()).map(Enum::name).toList());
    }

    /**
     * Sets the value of the current request.
     *
     * @param current the value
     * @return the filter with that value
     */
    public ScreenFilter withValue(String current) {
        return new ScreenFilter(name, label, operator, hint, widget, current, options);
    }

    /**
     * The values of a drop-down: the options, or {@code true} and {@code false} for a yes/no filter.
     *
     * @return the values to choose from
     */
    public List<String> choices() {
        return widget == FilterWidget.BOOLEAN ? List.of("true", "false") : options;
    }

    /**
     * Whether the option is the selected one.
     *
     * @param option the option
     * @return {@code true} when the current value equals the option
     */
    public boolean selected(String option) {
        return option.equals(value);
    }

    /**
     * Whether the filter is set.
     *
     * @return {@code true} when the current request filters on it
     */
    public boolean active() {
        return !value.isEmpty();
    }

    /**
     * Describes an option for people: an enum constant in words, {@code true} and {@code false} as yes and no.
     *
     * @param option an option
     * @return the text of the option
     */
    public String optionLabel(String option) {
        return switch (option) {
            case "true" -> "Yes";
            case "false" -> "No";
            default -> Screens.humanize(option.toLowerCase(Locale.ROOT));
        };
    }

    // Range filters are named <field><Operator>; the label is the field, the hint carries the operator
    private static String fieldOf(String name) {
        return RANGE_SUFFIXES.stream()
                .filter(name::endsWith)
                .findFirst()
                .map(suffix -> name.substring(0, name.length() - suffix.length()))
                .orElse(name);
    }

    private static String hintOf(Filter.Operator operator) {
        return switch (operator) {
            case EQUAL -> "is";
            case CONTAINS -> "contains";
            case MATCHES_REGEX -> "matches";
            case STARTS_WITH -> "starts with";
            case ENDS_WITH -> "ends with";
            case GREATER_THAN -> "greater than";
            case GREATER_THAN_OR_EQUAL -> "at least";
            case LESS_THAN -> "less than";
            case LESS_THAN_OR_EQUAL -> "at most";
            case FULL_TEXT -> "search";
        };
    }
}
