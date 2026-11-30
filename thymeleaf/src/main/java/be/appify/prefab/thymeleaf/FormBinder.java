package be.appify.prefab.thymeleaf;

import be.appify.prefab.core.domain.BinaryUpload;
import be.appify.prefab.core.service.Reference;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.springframework.core.convert.ConversionException;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;

/**
 * Turns the text of a submitted form into the request record of an operation. It follows the record components: nested
 * records bind from {@code parent.child} names, lists from {@code list[0]} names, enums by name, numbers, dates and
 * times by their ISO form, references by id and files from uploads. A value that cannot be converted is reported
 * against its input and never aborts the binding of the other inputs.
 *
 * <p>Rows of a list that were left entirely empty are dropped and the remaining rows are numbered again from 0. The
 * numbering of the {@link Binding#values() returned values} is the one the validation errors refer to, so a form shown
 * again lines up its errors with its rows.
 */
final class FormBinder {
    private static final ConversionService CONVERSION = DefaultConversionService.getSharedInstance();
    private static final Map<Class<?>, Function<String, Object>> TEMPORALS = Map.of(
            LocalDate.class, LocalDate::parse,
            LocalTime.class, LocalTime::parse,
            LocalDateTime.class, LocalDateTime::parse,
            Instant.class, FormBinder::instant,
            OffsetDateTime.class, text -> instant(text).atOffset(ZoneOffset.UTC),
            ZonedDateTime.class, text -> instant(text).atZone(ZoneOffset.UTC));

    private final FormValues submitted;
    private final Map<String, List<String>> texts = new LinkedHashMap<>();
    private final Map<String, BinaryUpload> files = new LinkedHashMap<>();
    private final Map<String, List<String>> errors = new LinkedHashMap<>();

    private FormBinder(FormValues submitted) {
        this.submitted = submitted;
    }

    /**
     * Binds a request record.
     *
     * @param type   the request record
     * @param values what was submitted
     * @param <T>    the request type
     * @return the record and what went wrong
     */
    static <T> Binding<T> bind(Class<T> type, FormValues values) {
        var binder = new FormBinder(values);
        var value = binder.record(type, "", "");
        values.carriedOver().forEach(binder.texts::put);
        return new Binding<>(type.cast(value), binder.errors, FormValues.of(binder.texts, binder.files));
    }

    /**
     * The outcome of binding.
     *
     * @param value  the record; {@code null} when it could not be created; components are {@code null} (or the default
     *               of a primitive) where the text of the input could not be converted
     * @param errors the conversion errors by path; the empty path holds failures of the form as a whole
     * @param values the submitted text, with the rows of lists numbered again
     * @param <T>    the request type
     */
    record Binding<T>(T value, Map<String, List<String>> errors, FormValues values) {
    }

    // `from` is where the text was submitted, `to` where it is kept: they differ once empty rows of a list are dropped
    private Object record(Class<?> type, String from, String to) {
        var components = type.getRecordComponents();
        var arguments = new Object[components.length];
        var parameters = new Class<?>[components.length];
        for (var i = 0; i < components.length; i++) {
            var component = components[i];
            parameters[i] = component.getType();
            arguments[i] = value(component.getGenericType(), component.getType(),
                    path(from, component.getName()), path(to, component.getName()));
        }
        try {
            Constructor<?> constructor = type.getDeclaredConstructor(parameters);
            constructor.setAccessible(true);
            return constructor.newInstance(arguments);
        } catch (InvocationTargetException e) {
            fail(to, e.getCause() == null || e.getCause().getMessage() == null
                    ? FormMessages.INVALID : e.getCause().getMessage());
            return null;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot create %s from a form".formatted(type.getName()), e);
        }
    }

    private Object value(Type generic, Class<?> raw, String from, String to) {
        if (BinaryUpload.class.isAssignableFrom(raw)) {
            return submitted.file(from).map(upload -> {
                files.put(to, upload);
                return upload;
            }).orElse(null);
        }
        if (Collection.class.isAssignableFrom(raw)) {
            return collection(generic, raw, from, to);
        }
        if (raw.isRecord() && raw != Reference.class) {
            return submitted.filled(from) ? record(raw, from, to) : null;
        }
        return scalar(raw, from, to);
    }

    private Object collection(Type generic, Class<?> raw, String from, String to) {
        var element = generic instanceof ParameterizedType parameterized
                && parameterized.getActualTypeArguments().length == 1
                ? parameterized.getActualTypeArguments()[0] : Object.class;
        var elementClass = rawClass(element);
        var items = new ArrayList<Object>();
        var row = 0;
        for (var index : submitted.indexes(from)) {
            var rowFrom = "%s[%d]".formatted(from, index);
            if (!submitted.filled(rowFrom)) {
                continue;
            }
            items.add(value(element, elementClass, rowFrom, "%s[%d]".formatted(to, row++)));
        }
        return Set.class.isAssignableFrom(raw) ? new LinkedHashSet<>(items) : List.copyOf(items);
    }

    private Object scalar(Class<?> type, String from, String to) {
        if (type == boolean.class || type == Boolean.class) {
            var checked = submitted.text(from)
                    .map(text -> text.equalsIgnoreCase("true") || text.equalsIgnoreCase("on")).orElse(false);
            texts.put(to, List.of(String.valueOf(checked)));
            return checked;
        }
        var shown = submitted.shown(from);
        if (!shown.isEmpty()) {
            texts.put(to, List.of(shown));
        }
        var text = submitted.text(from);
        if (text.isEmpty()) {
            if (type.isPrimitive()) {
                fail(to, FormMessages.REQUIRED);
            }
            return defaultOf(type);
        }
        try {
            return convert(text.get(), type);
        } catch (IllegalArgumentException | DateTimeParseException | ConversionException e) {
            fail(to, messageFor(type));
            return defaultOf(type);
        }
    }

    private static Object convert(String text, Class<?> type) {
        if (type == String.class || type == CharSequence.class || type == Object.class) {
            return text;
        }
        var trimmed = text.trim();
        var converter = TEMPORALS.get(type);
        if (converter != null) {
            return converter.apply(trimmed);
        }
        return type == Reference.class ? Reference.fromId(trimmed) : CONVERSION.convert(trimmed, type);
    }

    // datetime-local inputs have no offset: read them as UTC, as the forms show them
    private static Instant instant(String text) {
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException e) {
            return LocalDateTime.parse(text).toInstant(ZoneOffset.UTC);
        }
    }

    private static Object defaultOf(Class<?> type) {
        return type.isPrimitive() ? Array.get(Array.newInstance(type, 1), 0) : null;
    }

    private static String messageFor(Class<?> type) {
        if (type == LocalDate.class) {
            return FormMessages.DATE;
        }
        if (type == LocalTime.class) {
            return FormMessages.TIME;
        }
        if (type == LocalDateTime.class || type == Instant.class || type == OffsetDateTime.class
                || type == ZonedDateTime.class) {
            return FormMessages.DATE_TIME;
        }
        if (Number.class.isAssignableFrom(type) || type.isPrimitive()) {
            return FormMessages.NUMBER;
        }
        return type.isEnum() ? FormMessages.CHOICE : FormMessages.INVALID;
    }

    private void fail(String path, String message) {
        errors.computeIfAbsent(path, ignored -> new ArrayList<>()).add(message);
    }

    private static String path(String prefix, String name) {
        return prefix.isEmpty() ? name : prefix + "." + name;
    }

    static Class<?> rawClass(Type type) {
        return switch (type) {
            case Class<?> raw -> raw;
            case ParameterizedType parameterized -> (Class<?>) parameterized.getRawType();
            default -> Object.class;
        };
    }
}
