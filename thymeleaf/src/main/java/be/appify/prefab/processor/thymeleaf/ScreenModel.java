package be.appify.prefab.processor.thymeleaf;

import be.appify.prefab.core.annotations.Computed;
import be.appify.prefab.processor.CaseUtil;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.frontend.FrontendPlugin;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.OperationField;
import be.appify.prefab.processor.operation.ViewOperations;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.thymeleaf.FieldType;
import be.appify.prefab.thymeleaf.Screens;
import com.palantir.javapoet.ClassName;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.lang.model.element.TypeElement;
import org.springframework.data.annotation.Version;

/** Derives the {@link Screen} of an aggregate or view from its operations, which is all the writer works from. */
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

    /** The screen of an aggregate, or empty when it is polymorphic or none of its operations becomes a screen. */
    Optional<Screen> of(AggregateOperations aggregate, List<Operation> exposed) {
        if (aggregate.isPolymorphic()) {
            return Optional.empty();
        }
        var element = (TypeElement) aggregate.source();
        var manifest = ClassManifest.of(element, context.processingEnvironment());
        var list = first(exposed, Operation.GetList.class);
        var detail = first(exposed, Operation.GetById.class);
        var fields = list.or(() -> detail).map(operation -> operation.result().fields()).orElse(List.of());
        var service = ClassName.get(aggregate.packageName() + ".application", aggregate.simpleName() + "Service");
        var hidden = hiddenInLists(manifest);
        var computed = manifest.methodsWith(Computed.class).stream()
                .map(method -> method.getSimpleName().toString()).collect(Collectors.toSet());
        var columns = fields.stream()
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
                "/ui/" + ControllerUtil.pathOf(aggregate),
                Screens.humanize(aggregate.simpleName()),
                Screens.humanize(aggregate.plural()),
                fields,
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
                element)).filter(Screen::hasScreens);
    }

    /** The screen of a view, or empty when none of its operations becomes a screen. */
    Optional<Screen> of(ViewOperations view, List<Operation> exposed) {
        var list = exposed.stream().filter(operation -> operation instanceof Operation.ViewQuery query
                && query.mode() == Operation.ViewQuery.ViewMode.LIST).findFirst();
        var detail = exposed.stream().filter(operation -> operation instanceof Operation.ViewQuery query
                && query.mode() == Operation.ViewQuery.ViewMode.BY_ID).findFirst();
        var fields = list.or(() -> detail).map(operation -> operation.result().fields()).orElse(List.of());
        var columns = fields.stream()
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
                fields,
                columns,
                Set.of(),
                viewIdAccessor(view, fields),
                list,
                detail,
                List.of(),
                list.map(operation -> ((Operation.ViewQuery) operation).filters()).orElse(List.of()),
                Optional.empty(),
                Optional.empty(),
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

    private static Set<String> hiddenInLists(ClassManifest manifest) {
        var hidden = manifest.fields().stream()
                .filter(field -> field.hasAnnotation(Version.class))
                .map(VariableManifest::name)
                .collect(Collectors.toSet());
        manifest.idField().map(VariableManifest::name).ifPresent(hidden::add);
        manifest.parent().map(VariableManifest::name).ifPresent(hidden::add);
        return hidden;
    }

    private static <T extends Operation> Optional<Operation> first(List<Operation> operations, Class<T> type) {
        return operations.stream().filter(type::isInstance).findFirst();
    }
}
