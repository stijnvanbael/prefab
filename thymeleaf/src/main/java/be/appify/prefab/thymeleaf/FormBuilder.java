package be.appify.prefab.thymeleaf;

import be.appify.prefab.core.domain.BinaryUpload;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Negative;
import jakarta.validation.constraints.NegativeOrZero;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.lang.annotation.Annotation;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Builds the fields of a form from the request record of an operation: one input per record component, nested records
 * as groups, lists as rows, with the Bean Validation constraints of the record reflected as HTML constraint attributes
 * so that the browser already helps. The server stays authoritative: the same constraints are validated again on
 * submit.
 */
final class FormBuilder {
    /** The longest text that still gets a single line input; longer texts get a text area. */
    private static final int SINGLE_LINE = 255;

    private final FormDefinition definition;
    private final FormValues values;
    private final Map<String, List<String>> errors;
    private final ReferenceChoices choices;
    private final Optional<String> growing;
    private final String screen;

    FormBuilder(
            FormDefinition definition,
            FormValues values,
            Map<String, List<String>> errors,
            ReferenceChoices choices,
            Optional<String> growing,
            String screen
    ) {
        this.definition = definition;
        this.values = values;
        this.errors = errors;
        this.choices = choices;
        this.growing = growing;
        this.screen = screen;
    }

    List<FormField> fields() {
        return components(definition.request(), "").stream().map(field -> field.withScreen(screen)).toList();
    }

    private List<FormField> components(Class<?> record, String prefix) {
        return Arrays.stream(record.getRecordComponents())
                .map(component -> component(component, prefix))
                .toList();
    }

    private FormField component(RecordComponent component, String prefix) {
        var path = prefix.isEmpty() ? component.getName() : prefix + "." + component.getName();
        var annotations = component.getAccessor().getAnnotations();
        var top = prefix.isEmpty();
        return field(new Spec(path, Screens.humanize(component.getName()), component.getGenericType(), annotations,
                top ? Optional.ofNullable(definition.help().get(component.getName())) : Optional.empty(),
                top ? Optional.ofNullable(definition.examples().get(component.getName())) : Optional.empty(),
                top ? Optional.ofNullable(definition.references().get(component.getName())) : Optional.empty(), top));
    }

    private record Spec(
            String path,
            String label,
            Type type,
            Annotation[] annotations,
            Optional<String> help,
            Optional<String> example,
            Optional<String> reference,
            boolean top
    ) {
    }

    private FormField field(Spec spec) {
        var raw = FormBinder.rawClass(spec.type());
        var constraints = Constraints.of(spec.annotations(), raw, spec.top());
        var errorsOfField = errors.getOrDefault(spec.path(), List.of());
        if (BinaryUpload.class.isAssignableFrom(raw)) {
            return upload(spec, errorsOfField);
        }
        if (Collection.class.isAssignableFrom(raw)) {
            return list(spec, constraints, errorsOfField);
        }
        if (raw.isEnum()) {
            return leaf(spec, InputKind.ENUM, "text", constraints, enumOptions(raw), errorsOfField);
        }
        if (raw.isRecord() && raw != Reference.class) {
            return new FormField(spec.path(), raw.getName(), spec.label(), InputKind.GROUP, "group", constraints.required(),
                    Map.of(), "", List.of(), errorsOfField, components(raw, spec.path()), spec.help(), spec.example());
        }
        var reference = spec.reference().flatMap(choices::of);
        if (reference.isPresent()) {
            return leaf(spec, InputKind.REFERENCE, "text", constraints,
                    withCurrent(reference.get(), values.shown(spec.path())), errorsOfField);
        }
        return leaf(spec, kindOf(raw), inputTypeOf(raw, constraints), constraints, List.of(), errorsOfField);
    }

    // The request record carries no constraints of a file: they come from the operation
    private FormField upload(Spec spec, List<String> errorsOfField) {
        var rule = spec.top() ? Optional.ofNullable(definition.uploads().get(spec.path())) : Optional.<UploadRule>empty();
        var attributes = rule.filter(found -> !found.contentTypes().isEmpty())
                .map(found -> Map.of("accept", String.join(",", found.contentTypes()))).orElse(Map.of());
        return new FormField(spec.path(), rawType(spec.type()), spec.label(), InputKind.BINARY, "file",
                rule.map(UploadRule::required).orElse(false), attributes, "", List.of(), errorsOfField, List.of(),
                spec.help(), spec.example());
    }

    private FormField leaf(
            Spec spec,
            InputKind kind,
            String inputType,
            Constraints constraints,
            List<FormOption> options,
            List<String> errorsOfField
    ) {
        return new FormField(spec.path(), rawType(spec.type()), spec.label(), kind, inputType, constraints.required(),
                constraints.attributes(), values.shown(spec.path()), options, errorsOfField, List.of(), spec.help(),
                spec.example());
    }

    // A list shows its rows, then one empty row to type into; the add button asks for one more
    private FormField list(Spec spec, Constraints constraints, List<String> errorsOfField) {
        var element = spec.type() instanceof ParameterizedType parameterized
                && parameterized.getActualTypeArguments().length == 1
                ? parameterized.getActualTypeArguments()[0] : Object.class;
        var filled = values.indexes(spec.path()).size();
        var shown = Math.max(filled + 1, values.rows(spec.path()) + (growing.filter(spec.path()::equals).isPresent() ? 1 : 0));
        var rows = new ArrayList<FormField>();
        for (var index = 0; index < shown; index++) {
            var path = "%s[%d]".formatted(spec.path(), index);
            rows.add(field(new Spec(path, "%s %d".formatted(spec.label(), index + 1), element, new Annotation[0],
                    Optional.empty(), Optional.empty(), Optional.empty(), false)));
        }
        return new FormField(spec.path(), rawType(spec.type()), spec.label(), InputKind.LIST, "list", constraints.required(), Map.of(),
                String.valueOf(shown), List.of(), errorsOfField, rows, spec.help(), spec.example());
    }

    private static List<FormOption> enumOptions(Class<?> type) {
        return Stream.of(type.getEnumConstants())
                .map(constant -> {
                    var value = ((Enum<?>) constant).name();
                    return new FormOption(value, Screens.humanize(value),
                            "prefab.enum.%s.%s.label".formatted(type.getCanonicalName(), value));
                })
                .toList();
    }

    // The value that is stored may have fallen outside the first choices: keep it selectable
    private static List<FormOption> withCurrent(List<FormOption> options, String current) {
        if (current.isEmpty() || options.stream().anyMatch(option -> option.value().equals(current))) {
            return options;
        }
        var all = new ArrayList<>(options);
        all.add(new FormOption(current, current));
        return all;
    }

    private static InputKind kindOf(Class<?> type) {
        if (type == boolean.class || type == Boolean.class) {
            return InputKind.BOOLEAN;
        }
        if (isNumber(type)) {
            return InputKind.NUMBER;
        }
        if (type == LocalDate.class) {
            return InputKind.DATE;
        }
        if (type == LocalTime.class) {
            return InputKind.TIME;
        }
        return isDateTime(type) ? InputKind.DATE_TIME : InputKind.TEXT;
    }

    private static String inputTypeOf(Class<?> type, Constraints constraints) {
        return switch (kindOf(type)) {
            case BOOLEAN -> "checkbox";
            case NUMBER -> "number";
            case DATE -> "date";
            case TIME -> "time";
            case DATE_TIME -> "datetime-local";
            default -> constraints.email() ? "email" : constraints.multiline() ? "textarea" : "text";
        };
    }

    private static boolean isNumber(Class<?> type) {
        return type.isPrimitive() && type != boolean.class && type != char.class || Number.class.isAssignableFrom(type);
    }

    private static boolean isDateTime(Class<?> type) {
        return type == LocalDateTime.class || type == Instant.class || type == OffsetDateTime.class
                || type == ZonedDateTime.class;
    }

    private static String rawType(Type type) {
        var raw = FormBinder.rawClass(type);
        return raw.isArray() ? raw.getComponentType().getCanonicalName() : raw.getCanonicalName();
    }

    /** The HTML view of the Bean Validation constraints of one component. */
    private record Constraints(boolean required, boolean email, boolean multiline, Map<String, String> attributes) {

        static Constraints of(Annotation[] annotations, Class<?> type, boolean top) {
            var attributes = new LinkedHashMap<String, String>();
            var required = type.isPrimitive() && type != boolean.class;
            var email = false;
            var maxLength = -1;
            for (var annotation : annotations) {
                switch (annotation) {
                    case NotNull ignored -> required = true;
                    case NotBlank ignored -> required = true;
                    case NotEmpty ignored -> required = true;
                    case Email ignored -> email = true;
                    case Size size -> {
                        if (size.min() > 0) {
                            attributes.put("minlength", String.valueOf(size.min()));
                        }
                        if (size.max() < Integer.MAX_VALUE) {
                            attributes.put("maxlength", String.valueOf(size.max()));
                            maxLength = size.max();
                        }
                    }
                    case Min min -> attributes.put("min", String.valueOf(min.value()));
                    case Max max -> attributes.put("max", String.valueOf(max.value()));
                    case DecimalMin min when min.inclusive() -> attributes.put("min", min.value());
                    case DecimalMax max when max.inclusive() -> attributes.put("max", max.value());
                    case PositiveOrZero ignored -> attributes.put("min", "0");
                    case NegativeOrZero ignored -> attributes.put("max", "0");
                    case Positive ignored when isWhole(type) -> attributes.put("min", "1");
                    case Negative ignored when isWhole(type) -> attributes.put("max", "-1");
                    case Pattern pattern -> attributes.put("pattern", pattern.regexp());
                    case Digits digits -> attributes.put("step", step(digits.fraction()));
                    default -> {
                    }
                }
            }
            if (isNumber(type)) {
                attributes.putIfAbsent("step", isWhole(type) ? "1" : "any");
            }
            // The request record of an operation bounds every text to 255 unless it is stored as unbounded text, so a text
            // without a bound there is a long one; inside a nested record it is just a text without a bound
            var multiline = type == String.class && (top ? maxLength < 0 || maxLength > SINGLE_LINE
                    : maxLength > SINGLE_LINE);
            return new Constraints(required, email, multiline, attributes);
        }

        private static boolean isWhole(Class<?> type) {
            return type == int.class || type == long.class || type == short.class || type == byte.class
                    || type == Integer.class || type == Long.class || type == Short.class || type == Byte.class
                    || type == BigInteger.class;
        }

        private static String step(int fraction) {
            return fraction <= 0 ? "1" : BigDecimal.ONE.movePointLeft(fraction).toPlainString();
        }
    }
}
