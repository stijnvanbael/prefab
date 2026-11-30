package be.appify.prefab.thymeleaf;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A form screen: the inputs of an operation, the problems found when it was submitted and the way back.
 *
 * @param title  the heading
 * @param action the path the form is submitted to
 * @param submit the label of the submit button
 * @param fields the inputs, in the order of the request record
 * @param errors the problems that belong to the form as a whole instead of one input
 * @param up     where the user goes back to
 */
public record FormScreen(
        String title,
        String action,
        String submit,
        List<FormField> fields,
        List<String> errors,
        Optional<ScreenLink> up
) implements Titled {

    /** Copies the lists so that the record stays immutable. */
    public FormScreen {
        fields = List.copyOf(fields);
        errors = List.copyOf(errors);
    }

    /**
     * A problem with one input, for the summary at the top of the form.
     *
     * @param label   the readable name of the input
     * @param anchor  the id of the input
     * @param message what is wrong
     */
    public record Problem(String label, String anchor, String message) {
    }

    /**
     * Whether the form needs the multipart encoding, because it has an input for a file.
     *
     * @return {@code true} when a file can be chosen
     */
    public boolean multipart() {
        return fields.stream().anyMatch(FormField::containsUpload);
    }

    /**
     * Whether anything is wrong.
     *
     * @return {@code true} when the form or one of its inputs has a problem
     */
    public boolean invalid() {
        return !errors.isEmpty() || !problems().isEmpty();
    }

    /**
     * The problems of all inputs, including nested ones, for the summary at the top of the form.
     *
     * @return the problems in the order of the inputs
     */
    public List<Problem> problems() {
        var problems = new ArrayList<Problem>();
        fields.forEach(field -> collect(field, problems));
        return problems;
    }

    private static void collect(FormField field, List<Problem> problems) {
        field.errors().forEach(message -> problems.add(new Problem(field.label(), field.id(), message)));
        field.children().forEach(child -> collect(child, problems));
    }
}
