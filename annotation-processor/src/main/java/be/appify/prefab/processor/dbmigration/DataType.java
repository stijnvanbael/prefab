package be.appify.prefab.processor.dbmigration;

import be.appify.prefab.core.api.CallOnly;
import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.core.domain.BinaryContent;
import be.appify.prefab.processor.error.PrefabProcessingException;
import be.appify.prefab.core.annotations.Text;
import be.appify.prefab.processor.AnnotationManifest;
import be.appify.prefab.processor.TypeManifest;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Stream;

@PrefabApi
@CallOnly
public interface DataType {
    /** Precision of a {@code BigDecimal} column without {@code @Decimal}. */
    int DEFAULT_PRECISION = 19;
    /** Scale of a {@code BigDecimal} column without {@code @Decimal}. */
    int DEFAULT_SCALE = 4;
    /** Precision of a {@code BigInteger} column without {@code @Decimal}. */
    int DEFAULT_BIG_INTEGER_PRECISION = 38;

    String toSql();

    default boolean requiresQuoting() {
        return false;
    }

    static DataType parse(String sql) {
        sql = sql.trim();
        if (sql.endsWith("[]")) {
            return Array.parse(sql);
        } else if (sql.startsWith("VARCHAR (") && sql.endsWith(")")) {
            return Varchar.parse(sql);
        } else if (sql.startsWith("DECIMAL (") && sql.endsWith(")")) {
            return Decimal.parse(sql);
        } else {
            return Primitive.fromSql(sql);
        }
    }

    static boolean isTextAnnotated(List<? extends AnnotationManifest<?>> annotations) {
        return annotations.stream().anyMatch(annotation -> annotation.type().is(Text.class));
    }

    static boolean hasSizeConstraint(List<? extends AnnotationManifest<?>> annotations) {
        return annotations.stream().anyMatch(annotation -> annotation.type().is(Size.class));
    }

    @SuppressWarnings("unchecked")
    private static DataType decimalOf(
            List<? extends AnnotationManifest<?>> annotations, int defaultPrecision, int defaultScale
    ) {
        return annotations.stream()
                .filter(annotation -> annotation.type().is(be.appify.prefab.core.annotations.Decimal.class))
                .map(annotation -> ((AnnotationManifest<be.appify.prefab.core.annotations.Decimal>) annotation).value())
                .findFirst()
                .map(DataType::decimalOf)
                .orElseGet(() -> new Decimal(defaultPrecision, defaultScale));
    }

    private static DataType bigIntegerColumn(DataType decimal) {
        if (decimal instanceof Decimal(var precision, var scale) && scale != 0) {
            throw new PrefabProcessingException(null, "@Decimal",
                    "precision = %d, scale = %d on a BigInteger field must have scale 0."
                            .formatted(precision, scale),
                    "use scale = 0, or change the field type to BigDecimal");
        }
        return decimal;
    }

    private static DataType decimalOf(be.appify.prefab.core.annotations.Decimal declared) {
        if (declared.precision() < 1 || declared.scale() < 0 || declared.scale() > declared.precision()) {
            throw new PrefabProcessingException(null, "@Decimal",
                    "precision = %d, scale = %d is not a valid decimal type."
                            .formatted(declared.precision(), declared.scale()),
                    "use a precision of at least 1 and a scale between 0 and the precision");
        }
        return new Decimal(declared.precision(), declared.scale());
    }

    @SuppressWarnings("unchecked")
    static DataType typeOf(TypeManifest type, List<? extends AnnotationManifest<?>> annotations) {
        if (type.isSingleValueType()) {
            var innerField = type.fields().getFirst();
            var mergedAnnotations = Stream.concat(annotations.stream(), innerField.annotations().stream()).toList();
            return typeOf(innerField.type().asBoxed(), mergedAnnotations);
        } else if (type.is(String.class) || type.isEnum() || type.is(Duration.class)) {
            if (type.is(String.class) && isTextAnnotated(annotations)) {
                return Primitive.TEXT;
            }
            var length = annotations.stream()
                    .filter(annotation -> annotation.type().is(Size.class))
                    .map(annotation -> ((AnnotationManifest<Size>) annotation).value().max())
                    .findFirst().orElse(255);
            return new Varchar(length);
        } else if (type.is(Integer.class)) {
            return Primitive.INTEGER;
        } else if (type.is(Long.class)) {
            return Primitive.BIGINT;
        } else if (type.is(Boolean.class)) {
            return Primitive.BOOLEAN;
        } else if (type.is(BigDecimal.class)) {
            return decimalOf(annotations, DEFAULT_PRECISION, DEFAULT_SCALE);
        } else if (type.is(BigInteger.class)) {
            return bigIntegerColumn(decimalOf(annotations, DEFAULT_BIG_INTEGER_PRECISION, 0));
        } else if (type.is(Double.class)) {
            return Primitive.DOUBLE_PRECISION;
        } else if (type.is(Float.class)) {
            return Primitive.REAL;
        } else if (type.is(Instant.class) || type.is(OffsetDateTime.class)) {
            return Primitive.TIMESTAMP;
        } else if (type.is(LocalDate.class)) {
            return Primitive.DATE;
        } else if (type.is(byte[].class) || type.is(BinaryContent.class)) {
            return Primitive.BYTEA;
        } else if (type.is(List.class)) {
            return new Array(typeOf(type.parameters().getFirst(), annotations));
        } else {
            throw new PrefabProcessingException(null, "Prefab",
                    "cannot map type [%s] to a database column.".formatted(type),
                    "if this is a custom domain type, annotate it with "
                            + "@be.appify.prefab.core.annotations.CustomType to exclude it from database-column "
                            + "generation, or implement a PrefabPlugin that returns a DataType from its "
                            + "dataTypeOf() method",
                    null);
        }
    }

    enum Primitive implements DataType {
        INTEGER,
        BIGINT,
        BOOLEAN,
        TIMESTAMP,
        DATE,
        BYTEA,
        TEXT,
        JSONB,
        DOUBLE_PRECISION("DOUBLE PRECISION"),
        REAL("REAL");

        private final String sql;

        Primitive() {
            this.sql = name();
        }

        Primitive(String sql) {
            this.sql = sql;
        }

        static Primitive fromSql(String sql) {
            return Stream.of(values())
                    .filter(primitive -> primitive.sql.equalsIgnoreCase(sql))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Unsupported data type: " + sql));
        }

        @Override
        public String toSql() {
            return sql;
        }

        @Override
        public String toString() {
            return sql;
        }

        @Override
        public boolean requiresQuoting() {
            return this == TEXT || this == TIMESTAMP || this == DATE;
        }
    }

    record Array(DataType elementType) implements DataType {
        @Override
        public String toSql() {
            return elementType.toSql() + "[]";
        }

        static DataType parse(String sql) {
            var elementTypeSql = sql.substring(0, sql.length() - 2).trim();
            return new Array(DataType.parse(elementTypeSql));
        }

        @Override
        public String toString() {
            return toSql();
        }
    }

    record Varchar(int length) implements DataType {
        @Override
        public String toSql() {
            return "VARCHAR (" + length + ")";
        }

        @Override
        public boolean requiresQuoting() {
            return true;
        }

        static DataType parse(String sql) {
            var lengthStr = sql.substring(9, sql.length() - 1).trim();
            var length = Integer.parseInt(lengthStr);
            return new Varchar(length);
        }

        @Override
        public String toString() {
            return toSql();
        }
    }

    record Decimal(int precision, int scale) implements DataType {
        @Override
        public String toSql() {
            return "DECIMAL (" + precision + ", " + scale + ")";
        }

        static DataType parse(String sql) {
            var paramsStr = sql.substring(9, sql.length() - 1).trim();
            var params = paramsStr.split(",");
            if (params.length != 2) {
                throw new IllegalArgumentException("Invalid DECIMAL type: " + sql);
            }
            var precision = Integer.parseInt(params[0].trim());
            var scale = Integer.parseInt(params[1].trim());
            return new Decimal(precision, scale);
        }

        @Override
        public String toString() {
            return toSql();
        }
    }

    /**
     * A custom SQL column type declared via {@code @DbColumn(type = "...") }.
     * The SQL type string is emitted verbatim in the generated DDL.
     */
    record Custom(String sqlType) implements DataType {
        @Override
        public String toSql() {
            return sqlType;
        }

        @Override
        public String toString() {
            return sqlType;
        }
    }
}