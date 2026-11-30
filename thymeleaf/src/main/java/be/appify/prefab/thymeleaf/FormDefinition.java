package be.appify.prefab.thymeleaf;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the generated screen controller knows about a form besides the request record: its heading, the label of the
 * submit button and the metadata of the operation's fields that cannot be read from the record, such as which text
 * field holds the id of another aggregate.
 *
 * @param request    the request record the form fills
 * @param title      the heading
 * @param submit     the label of the submit button
 * @param help       the {@code @Doc} text of fields by name
 * @param examples   the {@code @Example} value of fields by name
 * @param references the type of the aggregate a field refers to, by field name
 * @param uploads    what the operation demands of the file of a field, by field name
 */
public record FormDefinition(
        Class<?> request,
        String title,
        String submit,
        Map<String, String> help,
        Map<String, String> examples,
        Map<String, String> references,
        Map<String, UploadRule> uploads
) {

    /** Copies the maps so that the record stays immutable. */
    public FormDefinition {
        help = Map.copyOf(help);
        examples = Map.copyOf(examples);
        references = Map.copyOf(references);
        uploads = Map.copyOf(uploads);
    }

    /**
     * A form without field metadata.
     *
     * @param request the request record the form fills
     * @param title   the heading
     * @param submit  the label of the submit button
     * @return the definition
     */
    public static FormDefinition of(Class<?> request, String title, String submit) {
        return new FormDefinition(request, title, submit, Map.of(), Map.of(), Map.of(), Map.of());
    }

    /**
     * Adds the explanation of a field.
     *
     * @param field the field name
     * @param text  the explanation
     * @return the definition with it
     */
    public FormDefinition withHelp(String field, String text) {
        return new FormDefinition(request, title, submit, with(help, field, text), examples, references, uploads);
    }

    /**
     * Adds an example value of a field.
     *
     * @param field the field name
     * @param text  the example
     * @return the definition with it
     */
    public FormDefinition withExample(String field, String text) {
        return new FormDefinition(request, title, submit, help, with(examples, field, text), references, uploads);
    }

    /**
     * Declares that a field holds the id of an aggregate, so that the form offers the aggregates to choose from.
     *
     * @param field  the field name
     * @param target the fully qualified name of the referenced aggregate
     * @return the definition with it
     */
    public FormDefinition withReference(String field, String target) {
        return new FormDefinition(request, title, submit, help, examples, with(references, field, target), uploads);
    }

    /**
     * Declares what the operation demands of the file of a field, so that the form accepts only such a file.
     *
     * @param field        the field name
     * @param required     whether a file must be given
     * @param maxSize      the largest accepted size in bytes; negative when it is not limited
     * @param contentTypes the accepted media types; none when any is accepted
     * @return the definition with it
     */
    public FormDefinition withUpload(String field, boolean required, long maxSize, String... contentTypes) {
        return new FormDefinition(request, title, submit, help, examples, references,
                with(uploads, field, new UploadRule(required, maxSize, List.of(contentTypes))));
    }

    private static <V> Map<String, V> with(Map<String, V> map, String key, V value) {
        var copy = new LinkedHashMap<>(map);
        copy.put(key, value);
        return copy;
    }
}
