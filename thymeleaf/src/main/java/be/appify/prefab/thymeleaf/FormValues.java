package be.appify.prefab.thymeleaf;

import be.appify.prefab.core.binary.BinaryControllerUtil;
import be.appify.prefab.core.domain.BinaryUpload;
import be.appify.prefab.core.service.Reference;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.Temporal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartRequest;
import org.springframework.web.util.WebUtils;

/**
 * What a form holds as text: the values of a submitted request or of an existing aggregate, keyed by the path of the
 * input. Keeping the raw text is what lets a form be shown again, with the errors, without losing what the user typed,
 * even when it could not be converted to the type of the field.
 */
public final class FormValues {
    private static final String ROWS_PREFIX = "_rows:";
    private static final String ADD = "_add";

    private final Map<String, List<String>> texts;
    private final Map<String, BinaryUpload> files;

    private FormValues(Map<String, List<String>> texts, Map<String, BinaryUpload> files) {
        this.texts = texts;
        this.files = files;
    }

    static FormValues of(Map<String, List<String>> texts, Map<String, BinaryUpload> files) {
        return new FormValues(texts, files);
    }

    /**
     * No values: an empty form.
     *
     * @return the empty values
     */
    public static FormValues empty() {
        return new FormValues(Map.of(), Map.of());
    }

    /**
     * Reads the values of a submitted form, including the files of a multipart request.
     *
     * @param request the request
     * @return the values
     */
    public static FormValues of(HttpServletRequest request) {
        var texts = new LinkedHashMap<String, List<String>>();
        request.getParameterMap().forEach((name, values) -> texts.put(name, List.of(values)));
        var files = new LinkedHashMap<String, BinaryUpload>();
        var multipart = WebUtils.getNativeRequest(request, MultipartRequest.class);
        if (multipart != null) {
            multipart.getFileMap().forEach((name, file) -> upload(file).ifPresent(upload -> files.put(name, upload)));
        }
        return new FormValues(texts, files);
    }

    /**
     * Values for the given paths, mostly for tests.
     *
     * @param values the text of each input by path
     * @return the values
     */
    public static FormValues ofTexts(Map<String, String> values) {
        var texts = new LinkedHashMap<String, List<String>>();
        values.forEach((path, value) -> texts.put(path, List.of(value)));
        return new FormValues(texts, Map.of());
    }

    // A browser sends an empty part when no file was chosen
    private static Optional<BinaryUpload> upload(MultipartFile file) {
        return file.isEmpty() && (file.getOriginalFilename() == null || file.getOriginalFilename().isEmpty())
                ? Optional.empty() : Optional.of(BinaryControllerUtil.toUpload(file));
    }

    /**
     * Reads the current values of an existing aggregate into the shape of a request record, so that an update form
     * starts with what is stored. Binary content is never read, and neither is anything outside {@code readable}: a
     * field that the screens do not show (for example {@code @Omit}) must not leak into a form.
     *
     * @param source   the aggregate
     * @param shape    the request record the form fills
     * @param readable the names of the fields of the aggregate that a screen may show
     * @return the values
     */
    public static FormValues prefill(Object source, Class<?> shape, Set<String> readable) {
        var texts = new LinkedHashMap<String, List<String>>();
        for (var component : shape.getRecordComponents()) {
            if (readable.contains(component.getName())) {
                read(source, component.getName()).ifPresent(value ->
                        collect(component.getName(), component.getGenericType(), value, texts));
            }
        }
        return new FormValues(texts, Map.of());
    }

    private static Optional<Object> read(Object source, String name) {
        var capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        for (var candidate : List.of(name, "get" + capitalized, "is" + capitalized)) {
            try {
                return Optional.ofNullable(source.getClass().getMethod(candidate).invoke(source));
            } catch (NoSuchMethodException e) {
                continue;
            } catch (IllegalAccessException | InvocationTargetException e) {
                throw new IllegalStateException(
                        "Cannot read '%s' of %s to prefill a form".formatted(name, source.getClass().getName()), e);
            }
        }
        return Optional.empty();
    }

    private static void collect(String path, Type type, Object value, Map<String, List<String>> out) {
        if (value instanceof Collection<?> collection) {
            var element = elementType(type);
            var index = 0;
            for (var item : collection) {
                collect("%s[%d]".formatted(path, index++), element, item, out);
            }
            return;
        }
        if (value.getClass().isRecord() && !(value instanceof Reference<?>)) {
            for (var component : value.getClass().getRecordComponents()) {
                read(value, component.getName()).ifPresent(member ->
                        collect(path + "." + component.getName(), component.getGenericType(), member, out));
            }
            return;
        }
        text(value).ifPresent(text -> out.put(path, List.of(text)));
    }

    private static Type elementType(Type type) {
        return type instanceof ParameterizedType parameterized && parameterized.getActualTypeArguments().length == 1
                ? parameterized.getActualTypeArguments()[0] : Object.class;
    }

    private static Optional<String> text(Object value) {
        return switch (value) {
            case Reference<?> reference -> Optional.of(reference.id());
            case Enum<?> constant -> Optional.of(constant.name());
            case BigDecimal decimal -> Optional.of(decimal.toPlainString());
            case Instant instant -> Optional.of(LocalDateTime.ofInstant(instant, ZoneOffset.UTC).toString());
            case OffsetDateTime time -> Optional.of(time.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime().toString());
            case ZonedDateTime time -> Optional.of(time.withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime().toString());
            case Temporal temporal -> Optional.of(temporal.toString());
            case CharSequence sequence -> Optional.of(sequence.toString());
            case Number number -> Optional.of(number.toString());
            case Boolean bool -> Optional.of(bool.toString());
            default -> Optional.empty();
        };
    }

    /**
     * The first submitted text of an input.
     *
     * @param path the path of the input
     * @return the text; empty when nothing, or only blank text, was submitted
     */
    public Optional<String> text(String path) {
        return texts.getOrDefault(path, List.of()).stream().filter(text -> !text.isBlank()).findFirst();
    }

    /**
     * The text of an input as it should be shown again.
     *
     * @param path the path of the input
     * @return the text; empty when nothing was submitted
     */
    public String shown(String path) {
        return texts.getOrDefault(path, List.of()).stream().findFirst().orElse("");
    }

    /**
     * The file chosen for an input.
     *
     * @param path the path of the input
     * @return the upload; empty when no file was chosen
     */
    public Optional<BinaryUpload> file(String path) {
        return Optional.ofNullable(files.get(path));
    }

    /**
     * Whether anything was submitted for an input or for the inputs nested in it.
     *
     * @param path the path of the input
     * @return {@code true} when at least one non-blank value or file is held at or below the path
     */
    public boolean filled(String path) {
        return texts.entrySet().stream().anyMatch(entry -> isAtOrBelow(path, entry.getKey())
                && entry.getValue().stream().anyMatch(text -> !text.isBlank()))
                || files.keySet().stream().anyMatch(name -> isAtOrBelow(path, name));
    }

    /**
     * The indexes of the rows of a list that were submitted, in ascending order.
     *
     * @param path the path of the list
     * @return the indexes; gaps are kept so that rows keep their order
     */
    public SortedSet<Integer> indexes(String path) {
        var indexes = new TreeSet<Integer>();
        var pattern = Pattern.compile(Pattern.quote(path) + "\\[(\\d+)]");
        Stream.concat(texts.keySet().stream(), files.keySet().stream()).forEach(name -> {
            var matcher = pattern.matcher(name);
            if (matcher.lookingAt()) {
                indexes.add(Integer.parseInt(matcher.group(1)));
            }
        });
        return indexes;
    }

    /**
     * The number of rows a list was last shown with, so that adding a row does not drop the earlier empty ones.
     *
     * @param path the path of the list
     * @return the number of rows; 0 when the form did not say
     */
    public int rows(String path) {
        return text(ROWS_PREFIX + path).map(value -> {
            try {
                return Math.clamp(Integer.parseInt(value.trim()), 0, 50);
            } catch (NumberFormatException e) {
                return 0;
            }
        }).orElse(0);
    }

    /**
     * The list that the user asked to add a row to, from the add button that was pressed.
     *
     * @return the path of the list; empty when the form was submitted to be saved
     */
    public Optional<String> addRequested() {
        return text(ADD);
    }

    /**
     * The name of the hidden input that carries the number of rows of a list.
     *
     * @param path the path of the list
     * @return the input name
     */
    public static String rowsName(String path) {
        return ROWS_PREFIX + path;
    }

    /**
     * The control entries of the form (for example the number of rows of a list), which are not fields.
     *
     * @return the entries by name
     */
    Map<String, List<String>> carriedOver() {
        var carried = new LinkedHashMap<String, List<String>>();
        texts.forEach((name, values) -> {
            if (name.startsWith(ROWS_PREFIX) || name.equals(ADD)) {
                carried.put(name, values);
            }
        });
        return carried;
    }

    private static boolean isAtOrBelow(String path, String name) {
        return name.equals(path) || name.startsWith(path + ".") || name.startsWith(path + "[");
    }
}
