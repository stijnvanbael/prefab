package be.appify.prefab.processor.thymeleaf;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Computed;
import be.appify.prefab.core.annotations.DisplayField;
import be.appify.prefab.core.annotations.ScreenField;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.CaseUtil;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.error.NameSuggestions;
import be.appify.prefab.processor.frontend.FrontendPlugin;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.OperationField;
import be.appify.prefab.processor.operation.ParameterRole;
import be.appify.prefab.processor.operation.ViewOperations;
import be.appify.prefab.thymeleaf.FieldType;
import be.appify.prefab.thymeleaf.Screens;
import com.palantir.javapoet.ClassName;
import org.springframework.data.annotation.Version;

import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Derives the {@link Screen} of an aggregate or view from its operations, which is all the writer works from.
 */
final class ScreenModel {
    private static final Set<FieldType> SORTABLE_TYPES =
            Set.of(FieldType.TEXT, FieldType.NUMBER, FieldType.BOOLEAN, FieldType.DATE_TIME, FieldType.ENUM);
    private static final Set<FieldType> HIDDEN_IN_LISTS = Set.of(FieldType.BINARY, FieldType.OBJECT);

    private final PrefabContext context;
    private final FieldClassification classification;
    private final ScreenTargets targets;
    private final FrontendPlugin frontend;

    ScreenModel(PrefabContext context, FrontendPlugin frontend) {
        this.context = context;
        this.frontend = frontend;
        this.classification = new FieldClassification(context.processingEnvironment());
        this.targets = new ScreenTargets(context, frontend);
    }

    FieldClassification classification() {
        return classification;
    }

    ScreenTargets targets() {
        return targets;
    }

    /**
     * The screen of an aggregate, or empty when it is polymorphic or none of its operations becomes a screen.
     */
    Optional<Screen> of(AggregateOperations aggregate, List<Operation> exposed) {
        if (aggregate.isPolymorphic()) {
            return Optional.empty();
        }
        var element = (TypeElement) aggregate.source();
        var manifest = AggregateManifest.from(element, context.processingEnvironment());
        var list = first(exposed, Operation.GetList.class);
        var detail = first(exposed, Operation.GetById.class);
        var fields = list.or(() -> detail).map(operation -> operation.result().fields()).orElse(List.of());
        var service = ClassName.get(aggregate.packageName() + ".application", aggregate.simpleName() + "Service");
        var hidden = hiddenInLists(manifest);
        var displayedFields = screenFields(fields, manifest);
        var computed = manifest.methodsWith(Computed.class).stream()
                .map(method -> method.getSimpleName().toString()).collect(Collectors.toSet());
        var columns = displayedFields.stream()
                .filter(field -> !hidden.contains(field.name()))
                .filter(field -> !HIDDEN_IN_LISTS.contains(classification.typeOf(field.type())))
                .map(OperationField::name)
                .toList();
        var sortable = columns.stream()
                .filter(name -> !computed.contains(name))
                .filter(name -> fields.stream().filter(field -> field.name().equals(name))
                        .anyMatch(field -> SORTABLE_TYPES.contains(classification.typeOf(field.type()))))
                .collect(Collectors.toSet());
        var parent = aggregate.parent();
        return Optional.of(new Screen(
                aggregate.aggregate(),
                service,
                "/ui/" + aggregatePath(aggregate),
                Screens.humanize(aggregate.simpleName()),
                Screens.humanize(aggregate.plural()),
                displayedFields,
                columns,
                sortable,
                manifest.idField().map(VariableManifest::name),
                list,
                detail,
                exposed.stream().filter(Operation.Download.class::isInstance).map(Operation.Download.class::cast)
                        .toList(),
                list.map(operation -> ((Operation.GetList) operation).filters()).orElse(List.of()),
                parent,
                parent.flatMap(ref -> targets.detailPath(ref.type())),
                forms(exposed),
                displayField(fields, element),
                Optional.empty(),
                Optional.empty(),
                Screens.humanize(aggregate.simpleName()),
                element)).filter(Screen::hasScreens);
    }

    private static String aggregatePath(AggregateOperations aggregate) {
        var parent = aggregate.parent()
                .map(ref -> "%s/{%s}/".formatted(CaseUtil.toKebabCase(ref.plural()), ref.pathVariable()))
                .orElse("");
        return parent + CaseUtil.toKebabCase(aggregate.plural());
    }

    /**
     * The screen of a view, or empty when none of its operations becomes a screen.
     */
    Optional<Screen> of(ViewOperations view, List<Operation> exposed) {
        var list = exposed.stream().filter(operation -> operation instanceof Operation.ViewQuery query
                && query.mode() == Operation.ViewQuery.ViewMode.LIST).findFirst();
        var detail = exposed.stream().filter(operation -> operation instanceof Operation.ViewQuery query
                && query.mode() == Operation.ViewQuery.ViewMode.BY_ID).findFirst();
        var fields = list.or(() -> detail).map(operation -> operation.result().fields()).orElse(List.of());
        var displayedFields = screenFields(
                fields, ClassManifest.of(
                        (TypeElement) view.source(),
                        context.processingEnvironment()));
        var columns = displayedFields.stream()
                .filter(field -> !HIDDEN_IN_LISTS.contains(classification.typeOf(field.type())))
                .map(OperationField::name)
                .toList();
        var type = view.type();
        var plural = TypeManifest.of(((TypeElement) view.source()).asType(), context.processingEnvironment()).plural();
        return Optional.of(new Screen(
                type,
                ClassName.get(type.packageName() + ".application", type.simpleName() + "Service"),
                "/ui/" + CaseUtil.toKebabCase(plural),
                Screens.humanize(type.simpleName()),
                Screens.humanize(plural),
                displayedFields,
                columns,
                Set.of(),
                viewIdAccessor(view, fields),
                list,
                detail,
                List.of(),
                list.map(operation -> ((Operation.ViewQuery) operation).filters()).orElse(List.of()),
                Optional.empty(),
                Optional.empty(),
                forms(exposed),
                Optional.empty(),
                targets.detailPath(view.aggregate()),
                targets.detailAccess(view.aggregate()),
                Screens.humanize(view.aggregate().simpleName()),
                (TypeElement) view.source())).filter(Screen::hasScreens);
    }

    // A view is identified by the reference to its aggregate; without one its rows cannot link to a detail screen
    private Optional<String> viewIdAccessor(ViewOperations view, List<OperationField> fields) {
        return fields.stream()
                .filter(field -> classification.typeOf(field.type()) == FieldType.REFERENCE)
                .filter(field -> classification.referenceTarget(field.type()).filter(view.aggregate()::equals).isPresent())
                .map(OperationField::name)
                .findFirst();
    }

    // The operations that change something become forms, actions and confirmations; the others are screens or downloads
    private List<ScreenForm> forms(List<Operation> exposed) {
        var forms = new ArrayList<ScreenForm>();
        var creates = exposed.stream().filter(operation -> kindOf(operation) == ScreenForm.Kind.CREATE
                && supported(operation)).count();
        for (var operation : exposed) {
            var kind = kindOf(operation);
            if (kind == null || !supported(operation)) {
                continue;
            }
            var actual = kind == ScreenForm.Kind.EDIT && operation.input().type().isEmpty()
                    ? ScreenForm.Kind.ACTION : kind;
            forms.add(new ScreenForm(actual, operation, segment(actual, operation, creates)));
        }
        return forms;
    }

    private static String segment(ScreenForm.Kind kind, Operation operation, long creates) {
        var command = CaseUtil.toKebabCase(operation.name());
        return kind == ScreenForm.Kind.CREATE
                ? creates > 1 ? "/new/" + command : "/new"
                : "/{id}/" + command;
    }

    private static ScreenForm.Kind kindOf(Operation operation) {
        return switch (operation) {
            case Operation.Create ignored -> ScreenForm.Kind.CREATE;
            case Operation.AsyncCreate ignored -> ScreenForm.Kind.CREATE;
            case Operation.Update ignored -> ScreenForm.Kind.EDIT;
            case Operation.AsyncUpdate ignored -> ScreenForm.Kind.EDIT;
            case Operation.Delete ignored -> ScreenForm.Kind.DELETE;
            case Operation.ViewCommand command -> switch (command.kind()) {
                case CREATE -> ScreenForm.Kind.CREATE;
                case UPDATE -> ScreenForm.Kind.EDIT;
                case DELETE -> ScreenForm.Kind.DELETE;
            };
            default -> null;
        };
    }

    // A form needs a request record to bind; an operation that is keyed by something other than the id of the item
    // (a path variable of the REST create or update) has no screen
    private boolean supported(Operation operation) {
        var service = operation.service();
        if (!service.parametersWith(ParameterRole.KEY).isEmpty() || service.parametersWith(ParameterRole.REQUEST).size() > 1) {
            return false;
        }
        var kind = kindOf(operation);
        var request = operation.input().type();
        if (kind == ScreenForm.Kind.CREATE) {
            return request.filter(this::isRecord).isPresent();
        }
        if (service.parametersWith(ParameterRole.ID).isEmpty()) {
            return false;
        }
        return kind == ScreenForm.Kind.DELETE ? request.isEmpty() : request.isEmpty() || isRecord(request.get());
    }

    // The request records of an aggregate are generated in the same round, so they cannot be looked up yet: they are
    // records by construction. A type of the application, such as the form of a view, has to be one.
    private boolean isRecord(ClassName type) {
        var element = context.processingEnvironment().getElementUtils().getTypeElement(type.canonicalName());
        return element == null || element.getKind() == ElementKind.RECORD;
    }

    // Prefer explicit metadata; infer only when a single conventional text component exists.
    private Optional<String> displayField(List<OperationField> fields, TypeElement type) {
        var configured = Optional.ofNullable(type.getAnnotation(DisplayField.class)).map(DisplayField::value);
        if (configured.isPresent()) {
            var name = configured.orElseThrow();
            var textFields = fields.stream()
                    .filter(field -> classification.typeOf(field.type()) == FieldType.TEXT)
                    .map(OperationField::name)
                    .toList();
            if (!textFields.contains(name)) {
                context.processingEnvironment().getMessager().printMessage(
                        Diagnostic.Kind.ERROR,
                        NameSuggestions.withHint(
                                "@DisplayField must name a text component of the aggregate: " + name + ".",
                                name, textFields),
                        type);
                return Optional.empty();
            }
            return configured;
        }
        var candidates = Stream.of("name", "title", "label")
                .filter(candidate -> fields.stream().anyMatch(field -> field.name().equals(candidate)
                        && classification.typeOf(field.type()) == FieldType.TEXT))
                .toList();
        if (candidates.size() > 1 && type.getAnnotation(Aggregate.class) != null) {
            context.processingEnvironment().getMessager().printMessage(
                    Diagnostic.Kind.WARNING,
                    "Ambiguous display field candidates " + candidates
                            + "; annotate the aggregate with @DisplayField", type);
        } else if (candidates.isEmpty() && type.getAnnotation(Aggregate.class) != null) {
            context.processingEnvironment().getMessager().printMessage(
                    Diagnostic.Kind.WARNING,
                    "No display field named name, title or label; annotate the aggregate with @DisplayField", type);
        }
        return candidates.size() == 1 ? Optional.of(candidates.getFirst()) : Optional.empty();
    }

    private static Set<String> hiddenInLists(AggregateManifest manifest) {
        var hidden = manifest.fields().stream()
                .filter(field -> field.hasAnnotation(Version.class))
                .map(VariableManifest::name)
                .collect(Collectors.toSet());
        manifest.idField().map(VariableManifest::name).ifPresent(hidden::add);
        manifest.parent().map(VariableManifest::name).ifPresent(hidden::add);
        return hidden;
    }

    private static List<OperationField> screenFields(List<OperationField> fields, ClassManifest manifest) {
        var byName = manifest.fields().stream().collect(Collectors.toMap(
                VariableManifest::name,
                field -> field,
                (first, ignored) -> first));
        return fields.stream()
                .sorted(Comparator.comparingInt(field -> Optional.ofNullable(byName.get(field.name()))
                        .flatMap(candidate -> candidate.getAnnotation(ScreenField.class))
                        .map(annotation -> annotation.value().order())
                        .orElse(Integer.MAX_VALUE)))
                .filter(field -> Optional.ofNullable(byName.get(field.name()))
                        .flatMap(candidate -> candidate.getAnnotation(ScreenField.class))
                        .map(annotation -> !annotation.value().hidden())
                        .orElse(true))
                .toList();
    }

    private static <T extends Operation> Optional<Operation> first(List<Operation> operations, Class<T> type) {
        return operations.stream().filter(type::isInstance).findFirst();
    }
}
