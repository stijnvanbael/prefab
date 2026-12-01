package be.appify.prefab.thymeleaf;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One input of a form: the frontend-owned counterpart of a field of a request record. Fields nest: a {@link
 * InputKind#GROUP} holds the fields of a nested record and a {@link InputKind#LIST} holds one row per element.
 *
 * @param path       the name under which the input is submitted, such as {@code name}, {@code address.street} or
 *                   {@code lines[0].sku}; it is also what validation errors are keyed by
 * @param javaType   the fully qualified raw Java type of the input
 * @param label      the readable name of the field
 * @param kind       how the field is offered for input
 * @param inputType  the HTML {@code type} of the {@code input} element, such as {@code text} or {@code email}
 * @param required   whether a value must be given
 * @param attributes the HTML constraint attributes derived from Bean Validation, such as {@code maxlength}
 * @param value      the text of the input as it was submitted or prefilled; empty when there is none
 * @param options    the choices of a select
 * @param errors     what is wrong with the value, in readable words
 * @param children   the fields of a group or the rows of a list
 * @param help       an explanation of the field, from {@code @Doc}
 * @param example    an example value, from {@code @Example}
 * @param screen     the fully qualified aggregate or view name
 */
public record FormField(
        String path,
        String javaType,
        String label,
        InputKind kind,
        String inputType,
        boolean required,
        Map<String, String> attributes,
        String value,
        List<FormOption> options,
        List<String> errors,
        List<FormField> children,
        Optional<String> help,
        Optional<String> example,
        String screen
) {

    /** Copies the collections so that the record stays immutable. */
    public FormField {
        attributes = Map.copyOf(attributes);
        options = List.copyOf(options);
        errors = List.copyOf(errors);
        children = List.copyOf(children);
    }

    /** Compatibility constructor for callers that do not supply declared type metadata. */
    public FormField(
            String path,
            String label,
            InputKind kind,
            String inputType,
            boolean required,
            Map<String, String> attributes,
            String value,
            List<FormOption> options,
            List<String> errors,
            List<FormField> children,
            Optional<String> help,
            Optional<String> example
    ) {
        this(path, Object.class.getName(), label, kind, inputType, required, attributes, value, options, errors,
                children, help, example, "");
    }

    /** Compatibility constructor for callers without screen localization metadata. */
    public FormField(
            String path,
            String javaType,
            String label,
            InputKind kind,
            String inputType,
            boolean required,
            Map<String, String> attributes,
            String value,
            List<FormOption> options,
            List<String> errors,
            List<FormField> children,
            Optional<String> help,
            Optional<String> example
    ) {
        this(path, javaType, label, kind, inputType, required, attributes, value, options, errors, children, help,
                example, "");
    }

    /**
     * The name of the input as the template needs it for {@code id} attributes: the path without characters that are
     * awkward in an identifier.
     *
     * @return the identifier
     */
    public String id() {
        return "field-" + path.replace('[', '-').replace("]", "").replace('.', '-');
    }

    /**
     * The template that renders the input.
     *
     * @return the logical template name
     */
    public String input() {
        return kind.input();
    }

    /** The message key of this field's label, or empty when no screen type was supplied. */
    public String labelKey() {
        return screen.isEmpty() ? "" : "prefab.%s.%s.label".formatted(screen, normalizedPath());
    }

    /** The message key of this field's help text, or empty when no screen type was supplied. */
    public String helpKey() {
        return screen.isEmpty() ? "" : "prefab.%s.%s.help".formatted(screen, normalizedPath());
    }

    /** Whether help text is available from the annotation or a message bundle. */
    public boolean hasHelp() {
        return help.isPresent();
    }

    /** Adds the screen type used to resolve labels and help, including on nested fields. */
    public FormField withScreen(String screenName) {
        return new FormField(path, javaType, label, kind, inputType, required, attributes, value, options, errors,
                children.stream().map(child -> child.withScreen(screenName)).toList(), help, example, screenName);
    }

    /**
     * Whether the field is wrong.
     *
     * @return {@code true} when it has at least one error
     */
    public boolean invalid() {
        return !errors.isEmpty();
    }

    /**
     * Whether the value is the given choice, for the {@code selected} attribute of an option.
     *
     * @param option the submitted value of the choice
     * @return {@code true} when it is the current value
     */
    public boolean selected(String option) {
        return value.equals(option);
    }

    /**
     * Whether a checkbox is ticked.
     *
     * @return {@code true} when the value is {@code true}
     */
    public boolean checked() {
        return Boolean.parseBoolean(value);
    }

    /**
     * The id of the element that describes the input (help and errors), for {@code aria-describedby}.
     *
     * @return the identifier of the description
     */
    public String describedBy() {
        return id() + "-description";
    }

    /**
     * Whether there is anything to describe the input with.
     *
     * @return {@code true} when the field has help or errors
     */
    public boolean described() {
        return help.isPresent() || !screen.isEmpty() || invalid();
    }

    /**
     * Whether the field is a file upload.
     *
     * @return {@code true} for a binary
     */
    public boolean upload() {
        return kind == InputKind.BINARY;
    }

    /**
     * Whether this field or any field nested in it is a file upload, which makes the form multipart.
     *
     * @return {@code true} when a file can be chosen somewhere in the field
     */
    public boolean containsUpload() {
        return upload() || children.stream().anyMatch(FormField::containsUpload);
    }

    /**
     * The value of an HTML constraint attribute.
     *
     * @param name the attribute, such as {@code maxlength}
     * @return the value; {@code null} when the field has no such constraint, which makes Thymeleaf leave the attribute out
     */
    public String attribute(String name) {
        return attributes.get(name);
    }

    /**
     * The example value, for the placeholder of the input.
     *
     * @return the example; {@code null} when there is none, which makes Thymeleaf leave the attribute out
     */
    public String placeholder() {
        return example.orElse(null);
    }

    /**
     * Replaces the errors of the field.
     *
     * @param newErrors what is wrong with the value
     * @return the field with those errors
     */
    public FormField withErrors(List<String> newErrors) {
        return new FormField(path, javaType, label, kind, inputType, required, attributes, value, options, newErrors,
                children, help, example, screen);
    }

    private String normalizedPath() {
        return path.replaceAll("\\[\\d+\\]", "[]");
    }
}
