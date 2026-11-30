package be.appify.prefab.thymeleaf;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriUtils;

/** Small helpers the generated screen controllers share. */
public final class Screens {
    /** The page size of a list screen when the request does not choose one. */
    public static final int DEFAULT_PAGE_SIZE = 20;
    /** The largest page size a list screen accepts, whatever the request asks for. */
    public static final int MAX_PAGE_SIZE = 100;
    /** How many children a parent's detail screen lists before it links to the full child list. */
    public static final int CHILD_PAGE_SIZE = 5;

    private Screens() {
    }

    /**
     * Turns a camel-case name into readable words: {@code priceGreaterThan} becomes {@code Price greater than}.
     *
     * @param name a field or type name
     * @return the humanized name with a leading capital
     */
    public static String humanize(String name) {
        if (name == null || name.isEmpty()) {
            return "";
        }
        var words = name.replaceAll("([a-z0-9])([A-Z])", "$1 $2")
                .replaceAll("([A-Z]+)([A-Z][a-z])", "$1 $2")
                .replace('_', ' ')
                .trim()
                .toLowerCase(Locale.ROOT);
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    /**
     * Fills the {@code {}} placeholders of a path template with percent-encoded path segments.
     *
     * @param template the path, such as {@code /ui/products/{}/product-variants}
     * @param segments the values, in order of the placeholders
     * @return the path
     */
    public static String path(String template, String... segments) {
        var path = new StringBuilder();
        var from = 0;
        for (var segment : segments) {
            var placeholder = template.indexOf("{}", from);
            if (placeholder < 0) {
                throw new IllegalArgumentException("Path template '%s' has fewer placeholders than the %d values given"
                        .formatted(template, segments.length));
            }
            path.append(template, from, placeholder).append(encode(segment));
            from = placeholder + 2;
        }
        return path.append(template.substring(from)).toString();
    }

    /**
     * Appends one percent-encoded segment to a path.
     *
     * @param base    the path
     * @param segment the segment, such as an id
     * @return {@code base/segment}
     */
    public static String child(String base, String segment) {
        return base + "/" + encode(segment);
    }

    /**
     * Percent-encodes a value for use as a single path segment.
     *
     * @param segment the value
     * @return the encoded value
     */
    public static String encode(String segment) {
        return UriUtils.encodePathSegment(segment, StandardCharsets.UTF_8);
    }

    /**
     * Redirects to a screen and has it show a message once (post/redirect/get).
     *
     * @param redirect the flash scope of the redirect
     * @param path     the path to redirect to
     * @param message  the message the screen shows once
     * @return the view name of the redirect
     */
    public static String redirect(RedirectAttributes redirect, String path, String message) {
        redirect.addFlashAttribute(FlashMessage.ATTRIBUTE, new FlashMessage(message));
        return "redirect:" + path;
    }

    /**
     * The text that names an item to a person.
     *
     * @param value    the value of the display field; possibly {@code null}
     * @param fallback what to show when there is no usable value, normally the id
     * @return the value as text, or the fallback when it is {@code null} or blank
     */
    public static String label(Object value, String fallback) {
        return value == null || value.toString().isBlank() ? fallback : value.toString();
    }

    /**
     * Treats an empty filter input as "not set", because a browser submits every field of a filter form.
     *
     * @param value the submitted value
     * @return the value, or {@code null} when it is {@code null} or blank
     */
    public static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * Collects the filter values of a request for the screen, dropping the ones that are not set.
     *
     * @param namesAndValues alternating filter names and the values bound from the request
     * @return the set filters by name, in the given order, as the text that is shown in the filter input
     */
    public static Map<String, String> filterValues(Object... namesAndValues) {
        var values = new LinkedHashMap<String, String>();
        for (var i = 0; i + 1 < namesAndValues.length; i += 2) {
            var value = namesAndValues[i + 1];
            if (value != null && !value.toString().isBlank()) {
                values.put(String.valueOf(namesAndValues[i]), value.toString());
            }
        }
        return values;
    }
}
