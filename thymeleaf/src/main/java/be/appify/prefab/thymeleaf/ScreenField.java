package be.appify.prefab.thymeleaf;

import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.service.Reference;
import org.springframework.context.i18n.LocaleContextHolder;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.Optional;

/**
 * A value on a list row or detail screen, ready to render: the frontend-owned counterpart of a response field.
 *
 * @param name     the field name, as in {@code ClassManifest.responseFields()}
 * @param label    the readable name of the field
 * @param type     how the field is presented
 * @param value    the raw value; {@code null} when the field is empty
 * @param text     the value as shown; empty when the field is empty
 * @param href     where the value links to: a referenced aggregate's detail screen or a binary's download
 * @param javaType the fully qualified raw Java type of the field
 * @param screen   the fully qualified aggregate or view name
 */
public record ScreenField(
        String name,
        String label,
        FieldType type,
        Object value,
        String text,
        Optional<String> href,
        String javaType,
        String screen
) {

    /** Compatibility constructor for callers that do not supply declared type or screen metadata. */
    public ScreenField(
            String name,
            String label,
            FieldType type,
            Object value,
            String text,
            Optional<String> href
    ) {
        this(name, label, type, value, text, href,
                value == null ? Object.class.getName() : value.getClass().getName(), "");
    }

    /**
     * Whether the field has a value.
     *
     * @return {@code false} when the value is {@code null} or has no text
     */
    public boolean present() {
        return value != null && !text.isEmpty();
    }

    /**
     * The widget that renders the field.
     *
     * @return the logical widget name
     */
    public String widget() {
        return type.widget();
    }

    /** The message key of this field's label, or empty when no screen type was supplied. */
    public String labelKey() {
        return screen.isEmpty() ? "" : "prefab.%s.%s.label".formatted(screen, name);
    }

    /** The message key of this enum or boolean value, or empty for other fields. */
    public String valueKey() {
        if (value instanceof Enum<?> enumeration) {
            return "prefab.enum.%s.%s.label".formatted(
                    enumeration.getDeclaringClass().getCanonicalName(), enumeration.name());
        }
        if (value instanceof Boolean bool) {
            return "prefab.boolean.%s".formatted(bool);
        }
        return "";
    }

    /**
     * Adds the declared Java type used to resolve a type-specific widget.
     *
     * @param declaredType fully qualified raw type name
     * @return the field with its declared type
     */
    public ScreenField withJavaType(String declaredType) {
        return new ScreenField(name, label, type, value, text, href, declaredType, screen);
    }

    /** Adds the fully qualified aggregate or view name used by field-specific widget overrides. */
    public ScreenField withScreen(String screenName) {
        return new ScreenField(name, label, type, value, text, href, javaType, screenName);
    }

    /**
     * A text field.
     *
     * @param name  the field name
     * @param value the value, possibly {@code null}
     * @return the field
     */
    public static ScreenField text(String name, Object value) {
        return of(name, FieldType.TEXT, value, string(value), null);
    }

    /**
     * A numeric field.
     *
     * @param name  the field name
     * @param value the value, possibly {@code null}
     * @return the field
     */
    public static ScreenField number(String name, Object value) {
        var text = value == null ? "" : formatNumber((Number) value, LocaleContextHolder.getLocale());
        return of(name, FieldType.NUMBER, value, text, null);
    }

    /**
     * A yes/no field.
     *
     * @param name  the field name
     * @param value the value, possibly {@code null}
     * @return the field
     */
    public static ScreenField bool(String name, Boolean value) {
        return of(name, FieldType.BOOLEAN, value, value == null ? "" : value ? "Yes" : "No", null);
    }

    /**
     * A date, time or timestamp field, formatted for the request locale.
     *
     * @param name  the field name
     * @param value the value, possibly {@code null}
     * @return the field
     */
    public static ScreenField dateTime(String name, Object value) {
        return of(name, FieldType.DATE_TIME, value, formatDateTime(value, LocaleContextHolder.getLocale()), null);
    }

    /**
     * An enum field, shown as readable words.
     *
     * @param name  the field name
     * @param value the value, possibly {@code null}
     * @return the field
     */
    public static ScreenField enumeration(String name, Enum<?> value) {
        return of(name, FieldType.ENUM, value, value == null ? "" : Screens.humanize(value.name()), null);
    }

    /**
     * A reference to another aggregate.
     *
     * @param name     the field name
     * @param value    the reference, possibly {@code null}
     * @param basePath the path of the referenced aggregate's detail screens; {@code null} when it has none, so the
     *                 id is shown without a link
     * @return the field
     */
    public static ScreenField reference(String name, Reference<?> value, String basePath) {
        if (value == null) {
            return of(name, FieldType.REFERENCE, null, "", null);
        }
        return of(name, FieldType.REFERENCE, value, value.id(),
                basePath == null ? null : Screens.child(basePath, value.id()));
    }

    /**
     * A binary field.
     *
     * @param name     the field name
     * @param value    the binary, possibly {@code null}
     * @param download the download path; {@code null} when the aggregate offers no download for the field
     * @return the field
     */
    public static ScreenField binary(String name, Binary value, String download) {
        return of(name, FieldType.BINARY, value, value == null ? "" : value.name(), value == null ? null : download);
    }

    /**
     * A field of any other type.
     *
     * @param name  the field name
     * @param value the value, possibly {@code null}
     * @return the field
     */
    public static ScreenField object(String name, Object value) {
        return of(name, FieldType.OBJECT, value, string(value), null);
    }

    private static ScreenField of(String name, FieldType type, Object value, String text, String href) {
        return new ScreenField(name, Screens.humanize(name), type, value, text, Optional.ofNullable(href),
                value == null ? Object.class.getName() : value.getClass().getName(), "");
    }

    private static String string(Object value) {
        return value == null ? "" : value.toString();
    }

    private static String formatNumber(Number value, Locale locale) {
        var format = NumberFormat.getNumberInstance(locale);
        format.setMaximumFractionDigits(20);
        if (value instanceof BigDecimal decimal) {
            format.setMinimumFractionDigits(Math.max(0, decimal.scale()));
        }
        return format.format(value);
    }

    private static String formatDateTime(Object value, Locale locale) {
        if (value == null) {
            return "";
        }
        if (value instanceof LocalDate date) {
            return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date);
        }
        if (value instanceof LocalTime time) {
            return DateTimeFormatter.ofLocalizedTime(FormatStyle.MEDIUM).withLocale(locale).format(time);
        }
        var formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale);
        return switch (value) {
            case LocalDateTime dateTime -> formatter.format(dateTime);
            case ZonedDateTime dateTime -> formatter.format(dateTime);
            case OffsetDateTime dateTime -> formatter.format(dateTime);
            case Instant instant -> formatter.withZone(ZoneId.systemDefault()).format(instant);
            default -> string(value);
        };
    }
}
