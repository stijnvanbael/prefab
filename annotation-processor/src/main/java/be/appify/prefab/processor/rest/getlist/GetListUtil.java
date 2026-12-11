package be.appify.prefab.processor.rest.getlist;

import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.Filters;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.core.spring.data.FullTextCondition;
import be.appify.prefab.core.spring.data.RangeCondition;
import be.appify.prefab.processor.AnnotationManifest;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.VariableManifest;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.TypeName;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.data.domain.Sort;

public class GetListUtil {
    private static final Set<String> RANGE_COMPARABLE_TYPES = Set.of(
            "java.lang.Byte", "java.lang.Short", "java.lang.Integer", "java.lang.Long", "java.lang.Float",
            "java.lang.Double", "java.math.BigDecimal", "java.math.BigInteger", "java.time.Instant",
            "java.time.LocalDate", "java.time.LocalDateTime", "java.time.LocalTime", "java.time.OffsetDateTime",
            "java.time.ZonedDateTime");

    /**
     * The sort that applies to a list operation when the client did not ask for one.
     *
     * @param getList the list operation
     * @return an expression yielding the {@code Sort}
     */
    public static CodeBlock defaultSort(GetList getList) {
        if (getList.sorted().length == 0) {
            return CodeBlock.of("$T.unsorted()", Sort.class);
        }
        return CodeBlock.of("$T.by($L)", Sort.class, Stream.of(getList.sorted())
                .map(order -> CodeBlock.of("new $T($T.$L, $S)",
                        Sort.Order.class,
                        Sort.Direction.class,
                        order.direction() == SortOrder.Direction.ASCENDING ? "ASC" : "DESC",
                        order.property()))
                .collect(CodeBlock.joining(", ")));
    }

    /**
     * The sort properties of a list that are not fields: a full-text search can be ordered by its relevance.
     *
     * @param manifest the aggregate that is listed
     * @return the names of the extra sortable properties, empty without a full-text filter
     */
    public static List<String> searchSortProperties(ClassManifest manifest) {
        return fullTextFiltersOf(filterPropertiesOf(manifest)).isEmpty()
                ? List.of()
                : List.of(FullTextCondition.RELEVANCE);
    }

    public static List<FilterManifest> filterPropertiesOf(ClassManifest manifest) {
        var declared = declaredFiltersOf(manifest);
        var fullText = fullTextFiltersOf(declared);
        return declared.stream()
                .filter(filter -> !filter.isFullText() || filter == fullText.getFirst())
                .map(filter -> filter.isFullText() ? FilterManifest.combined(fullText) : filter)
                .toList();
    }

    static List<FilterManifest> declaredFiltersOf(ClassManifest manifest) {
        return manifest.fields().stream()
                .filter(field -> field.hasAnnotation(Filter.class) || field.hasAnnotation(Filters.class))
                .flatMap(GetListUtil::filtersOf)
                .toList();
    }

    static boolean isFuzzy(List<FilterManifest> fullTextFilters) {
        return fullTextFilters.stream().anyMatch(FilterManifest::fuzzy);
    }

    /**
     * The filters that take text from the caller: full-text searches and filters on a text field. A search text of
     * unlimited length is expensive, so the service limits these parameters.
     */
    static List<FilterManifest> textFiltersOf(List<FilterManifest> filters) {
        return filters.stream()
                .filter(filter -> GetListServiceWriter.filterParamType(filter).equals(ClassName.get(String.class)))
                .toList();
    }

    static List<FilterManifest> fullTextFiltersOf(List<FilterManifest> filters) {
        return filters.stream().filter(FilterManifest::isFullText).toList();
    }

    static Stream<FilterManifest> filtersOf(VariableManifest field) {
        if (field.hasAnnotation(Filters.class)) {
            return multipleFilters(field);
        } else {
            return singleFilter(field);
        }
    }

    private static Stream<FilterManifest> multipleFilters(VariableManifest field) {
        return field.getAnnotation(Filters.class).stream().flatMap(filtersAnnotation ->
                        Stream.of(filtersAnnotation.value().value()))
                .map(filter -> FilterManifest.of(field, filter));
    }

    private static Stream<FilterManifest> singleFilter(VariableManifest field) {
        return field.getAnnotation(Filter.class)
                .map(AnnotationManifest::value)
                .map(filter -> FilterManifest.of(field, filter))
                .stream();
    }

    public record FilterManifest(
            VariableManifest field,
            Filter.Operator operator,
            boolean ignoreCase,
            List<String> searchedProperties,
            boolean fuzzy,
            double similarityThreshold,
            Map<String, Filter.Weight> weights,
            boolean typeahead,
            String language
    ) {

        static FilterManifest of(VariableManifest field, Filter filter) {
            if (filter.operator() == Filter.Operator.FULL_TEXT) {
                var parameter = filter.parameter().isBlank() ? field.name() : filter.parameter();
                return new FilterManifest(field.withName(parameter).withType(String.class), filter.operator(),
                        filter.ignoreCase(), List.of(field.name()), filter.fuzzy(), filter.similarityThreshold(),
                        Map.of(field.name(), filter.weight()), filter.typeahead(), filter.language());
            }

            var exposedField = !RangeCondition.isRange(filter.operator()) && field.type().isSingleValueType()
                    ? field.withType(String.class)
                    : field;
            return new FilterManifest(exposedField, filter.operator(), filter.ignoreCase(), List.of(), false,
                    filter.similarityThreshold(), Map.of(), false, "");
        }

        // Merges the declarations of a full-text parameter into one filter that searches all declared fields
        static FilterManifest combined(List<FilterManifest> fullTextFilters) {
            var first = fullTextFilters.getFirst();
            var fuzzy = fullTextFilters.stream().filter(FilterManifest::fuzzy).findFirst();
            var weights = new LinkedHashMap<String, Filter.Weight>();
            fullTextFilters.forEach(filter -> weights.putAll(filter.weights()));
            return new FilterManifest(
                    first.field(),
                    first.operator(),
                    first.ignoreCase(),
                    fullTextFilters.stream().flatMap(filter -> filter.searchedProperties().stream()).toList(),
                    fuzzy.isPresent(),
                    fuzzy.map(FilterManifest::similarityThreshold).orElse(first.similarityThreshold()),
                    weights,
                    first.typeahead(),
                    fullTextFilters.stream().map(FilterManifest::language).filter(language -> !language.isBlank())
                            .findFirst().orElse(""));
        }

        public boolean isRange() {
            return RangeCondition.isRange(operator);
        }

        boolean isFullText() {
            return operator == Filter.Operator.FULL_TEXT;
        }

        public String parameterName() {
            return field.name() + switch (operator) {
                case GREATER_THAN -> "GreaterThan";
                case GREATER_THAN_OR_EQUAL -> "GreaterThanOrEqual";
                case LESS_THAN -> "LessThan";
                case LESS_THAN_OR_EQUAL -> "LessThanOrEqual";
                default -> "";
            };
        }
    }

    public static TypeName filterParameterType(FilterManifest filter) {
        var field = filter.field();
        if (filter.isRange()) {
            return field.type().asBoxed().asTypeName();
        }
        return field.type().isSingleValueType()
                ? field.type().fields().getFirst().type().asBoxed().asTypeName()
                : declaredTypeName(field.type());
    }

    /**
     * Returns the type name for an equality filter parameter. Primitives are boxed because query parameters are
     * optional and a primitive has no valid class name.
     *
     * @param type the filtered field's type
     * @return the type name of the filter parameter
     */
    static TypeName declaredTypeName(TypeManifest type) {
        var boxed = type.asBoxed();
        return ClassName.get(boxed.packageName(), boxed.simpleName());
    }

    static boolean isRangeComparable(TypeManifest type) {
        var boxed = type.asBoxed();
        return RANGE_COMPARABLE_TYPES.contains(boxed.packageName() + "." + boxed.simpleName());
    }

    static List<FilterManifest> exampleFiltersOf(List<FilterManifest> filters) {
        return filters.stream().filter(filter -> !filter.isRange() && !filter.isFullText()).toList();
    }

    static List<FilterManifest> rangeFiltersOf(List<FilterManifest> filters) {
        return filters.stream().filter(FilterManifest::isRange).toList();
    }
}
