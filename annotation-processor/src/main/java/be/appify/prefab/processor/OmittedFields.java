package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Omit;
import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.Filters;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.core.annotations.operation.Update;
import java.lang.annotation.Annotation;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.tools.Diagnostic;

/**
 * Validates the use of {@link Omit}, independently of any frontend.
 *
 * <p>An omitted field must stay server-side. The rules below close every way in which a client could still observe or
 * set it, whichever frontend generates the operation: placement on something that is not an aggregate field, an
 * identifier, a filter, an autocomplete, a default sort order and a create or update parameter that would accept it.
 * Sorting by an omitted field in a request and the contents of {@code @ViewOf} views are checked where those are
 * generated.</p>
 */
final class OmittedFields {
    private final ProcessingEnvironment processingEnvironment;

    OmittedFields(ProcessingEnvironment processingEnvironment) {
        this.processingEnvironment = processingEnvironment;
    }

    void validate(RoundEnvironment environment) {
        var omitted = environment.getElementsAnnotatedWith(Omit.class).stream()
                .filter(element -> element.getKind() == ElementKind.FIELD)
                .map(VariableElement.class::cast)
                .toList();
        omitted.forEach(this::validatePlacement);
        owners(omitted).stream().filter(this::isAggregate).forEach(this::validateOwner);
    }

    private Set<TypeElement> owners(List<VariableElement> omitted) {
        var owners = new LinkedHashSet<TypeElement>();
        omitted.forEach(field -> owners.add((TypeElement) field.getEnclosingElement()));
        return owners;
    }

    private void validatePlacement(VariableElement field) {
        var owner = (TypeElement) field.getEnclosingElement();
        if (!isAggregate(owner)) {
            error(field, ("field '%s' of %s: only fields of an aggregate can be omitted. Value objects and events are "
                    + "shared with persistence and messaging, where the field must stay visible.\n"
                    + "Suggested fix: remove @Omit, or move the field to the aggregate root")
                    .formatted(field.getSimpleName(), owner.getSimpleName()));
        } else if (field.getAnnotation(org.springframework.data.annotation.Id.class) != null) {
            error(field, ("field '%s' of %s: the identifier cannot be omitted, clients need it to address the "
                    + "aggregate.\nSuggested fix: remove @Omit from the @Id field")
                    .formatted(field.getSimpleName(), owner.getSimpleName()));
        }
    }

    private void validateOwner(TypeElement owner) {
        var omittedFields = fieldsOf(owner).filter(field -> field.getAnnotation(Omit.class) != null).toList();
        omittedFields.forEach(field -> validateQueryability(field, owner));
        validateDefaultSort(owner, omittedFields);
        validateRequestParameters(owner, omittedFields);
    }

    private void validateQueryability(VariableElement field, TypeElement owner) {
        rejectCombination(field, owner, Filter.class, "@Filter");
        rejectCombination(field, owner, Filters.class, "@Filter");
        rejectCombination(field, owner, Autocomplete.class, "@Autocomplete");
    }

    private void rejectCombination(
            VariableElement field,
            TypeElement owner,
            Class<? extends Annotation> annotation,
            String name
    ) {
        if (field.getAnnotation(annotation) != null) {
            error(field, ("field '%s' of %s: an omitted field cannot be combined with %s, because clients could infer "
                    + "its value from the results.\nSuggested fix: remove %s or @Omit")
                    .formatted(field.getSimpleName(), owner.getSimpleName(), name, name));
        }
    }

    private void validateDefaultSort(TypeElement owner, List<VariableElement> omittedFields) {
        var getList = owner.getAnnotation(GetList.class);
        if (getList == null) {
            return;
        }
        var omittedNames = omittedFields.stream().map(field -> field.getSimpleName().toString()).toList();
        Stream.of(getList.sorted())
                .map(SortOrder::property)
                .filter(omittedNames::contains)
                .forEach(property -> error(owner, ("@GetList sorted: '%s' is omitted from responses, so the order of "
                        + "a result would reveal it.\nSuggested fix: sort by another property or remove @Omit")
                        .formatted(property)));
    }

    private void validateRequestParameters(TypeElement owner, List<VariableElement> omittedFields) {
        var guarded = omittedFields.stream()
                .filter(field -> !field.getAnnotation(Omit.class).writeOnly())
                .map(field -> field.getSimpleName().toString())
                .toList();
        owner.getEnclosedElements().stream()
                .filter(ExecutableElement.class::isInstance)
                .map(ExecutableElement.class::cast)
                .filter(method -> method.getAnnotation(Create.class) != null || method.getAnnotation(Update.class) != null)
                .forEach(method -> method.getParameters().stream()
                        .filter(parameter -> guarded.contains(parameter.getSimpleName().toString()))
                        .forEach(parameter -> error(parameter, ("parameter '%s' of %s would accept the omitted field "
                                + "from clients.\nSuggested fix: rename the parameter and derive the field from it, "
                                + "or use @Omit(writeOnly = true) to accept the field without ever returning it")
                                .formatted(parameter.getSimpleName(), method.getSimpleName()))));
    }

    private Stream<VariableElement> fieldsOf(TypeElement type) {
        return type.getEnclosedElements().stream()
                .filter(element -> element.getKind() == ElementKind.FIELD)
                .map(VariableElement.class::cast);
    }

    /** An aggregate root, or a subtype of a sealed aggregate. */
    private boolean isAggregate(TypeElement type) {
        return type.getAnnotation(Aggregate.class) != null || type.getInterfaces().stream()
                .map(DeclaredType.class::cast)
                .map(DeclaredType::asElement)
                .anyMatch(element -> element.getAnnotation(Aggregate.class) != null);
    }

    private void error(Element element, String message) {
        processingEnvironment.getMessager().printMessage(Diagnostic.Kind.ERROR, "[@Omit] " + message, element);
    }
}
