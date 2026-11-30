package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.Doc;
import be.appify.prefab.core.annotations.Example;
import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.core.annotations.rest.Create;
import be.appify.prefab.core.annotations.rest.Delete;
import be.appify.prefab.core.annotations.rest.GetById;
import be.appify.prefab.core.annotations.rest.GetList;
import be.appify.prefab.core.annotations.rest.Update;
import be.appify.prefab.core.annotations.rest.ViewOf;
import be.appify.prefab.core.view.ViewCommands;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.rest.ExposureResolver;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.getlist.GetListUtil;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.TypeName;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import org.springframework.data.domain.Pageable;

/**
 * The operations of a view or of a {@code ViewCommands} type, derived like {@link AggregateOperations}.
 *
 * @param type       the view, create form or command type
 * @param aggregate  the aggregate the view reads from or the commands write to
 * @param frontends  the frontends declared on the view with {@code @ViewOf(frontends = ...)}; empty when none
 * @param operations the operations in a stable order
 * @param source     the type element
 */
public record ViewOperations(
        ClassName type,
        ClassName aggregate,
        Set<String> frontends,
        List<Operation> operations,
        Element source
) {

    /** Copies the collections so that the record stays immutable. */
    public ViewOperations {
        frontends = Set.copyOf(frontends);
        operations = List.copyOf(operations);
    }

    /**
     * Derives the read operations of a {@code @ViewOf} view, or the create operation of a {@code @ViewOf} create form.
     *
     * @param view        the annotated view type
     * @param environment the processing environment
     * @return the operations; empty when the view declares none or does not name an aggregate
     */
    public static ViewOperations ofView(TypeElement view, ProcessingEnvironment environment) {
        var viewOf = view.getAnnotation(ViewOf.class);
        var aggregate = aggregateOf(view, environment);
        var frontends = viewOf == null ? Set.<String>of() : Set.of(viewOf.frontends());
        var operations = new ArrayList<Operation>();
        aggregate.ifPresent(aggregateType -> {
            var service = view.getSimpleName() + "Service";
            var manifest = ClassManifest.of(view, environment);
            var aggregateManifest = ClassManifest.of(aggregateType, environment);
            Optional.ofNullable(view.getAnnotation(GetById.class)).ifPresent(getById ->
                    operations.add(viewById(view, manifest, service, getById)));
            Optional.ofNullable(view.getAnnotation(GetList.class)).ifPresent(getList ->
                    operations.add(viewList(view, manifest, aggregateManifest, service, getList)));
            Optional.ofNullable(view.getAnnotation(Create.class)).ifPresent(create ->
                    operations.add(createForm(view, manifest, service, create)));
        });
        return new ViewOperations(ClassName.get(view),
                aggregate.map(ClassName::get).orElse(ClassName.get(view)), frontends, operations, view);
    }

    /**
     * Derives the operations of a type that implements {@code ViewCommands<Aggregate>}.
     *
     * @param commands    the command type
     * @param environment the processing environment
     * @return the operations; empty when the type is not a command type
     */
    public static ViewOperations ofCommands(TypeElement commands, ProcessingEnvironment environment) {
        var aggregate = commandAggregate(commands.asType(), environment, new HashSet<>());
        var operations = new ArrayList<Operation>();
        var service = commands.getSimpleName() + "Service";
        commands.getEnclosedElements().stream()
                .filter(element -> element.getKind() == ElementKind.METHOD)
                .filter(element -> element.getModifiers().contains(Modifier.PUBLIC))
                .map(ExecutableElement.class::cast)
                .forEach(method -> command(commands, service, method, environment).ifPresent(operations::add));
        return new ViewOperations(ClassName.get(commands),
                aggregate.map(ClassName::get).orElse(ClassName.get(commands)), Set.of(), operations, commands);
    }

    private static Operation viewById(TypeElement view, ClassManifest manifest, String service, GetById getById) {
        var viewName = ClassName.get(view);
        var parameters = List.of(
                new ServiceParameter(ParameterRole.ID, "id", ClassName.get(String.class)),
                new ServiceParameter(ParameterRole.PRINCIPAL, "principal",
                        ClassName.get("java.security", "Principal")));
        return new Operation.ViewQuery(new Operation.Header(
                "get" + view.getSimpleName(), "Get a %s by id".formatted(view.getSimpleName()),
                new ServiceBinding(service, "getById", parameters), Input.none(),
                new Result(ResultKind.VIEW, Optional.of(viewName), true, fields(manifest)),
                Access.of(getById.security()), exposure(view, getById.exposure()), Set.of(getById.frontends()), view),
                viewName, Operation.ViewQuery.ViewMode.BY_ID, List.of());
    }

    private static Operation viewList(
            TypeElement view,
            ClassManifest manifest,
            ClassManifest aggregate,
            String service,
            GetList getList
    ) {
        var viewName = ClassName.get(view);
        var filters = GetListUtil.filterPropertiesOf(aggregate);
        var parameters = new ArrayList<ServiceParameter>();
        parameters.add(new ServiceParameter(ParameterRole.PAGE, "pageable", ClassName.get(Pageable.class)));
        parameters.add(new ServiceParameter(ParameterRole.PRINCIPAL, "principal",
                ClassName.get("java.security", "Principal")));
        filters.forEach(filter -> parameters.add(new ServiceParameter(ParameterRole.FILTER,
                filter.parameterName(), GetListUtil.filterParameterType(filter))));
        var specs = filters.stream()
                .map(filter -> new FilterSpec(filter.parameterName(), GetListUtil.filterParameterType(filter),
                        filter.operator(), filter.ignoreCase()))
                .toList();
        var input = new Input(Optional.empty(), filters.stream()
                .map(filter -> new OperationField(filter.parameterName(), GetListUtil.filterParameterType(filter),
                        List.of(), Optional.empty(), Optional.empty()))
                .toList());
        return new Operation.ViewQuery(new Operation.Header(
                "list" + view.getSimpleName(), "List %s records".formatted(view.getSimpleName()),
                new ServiceBinding(service, "getList", parameters), input,
                new Result(ResultKind.PAGE, Optional.of(viewName), false, fields(manifest)),
                Access.of(getList.security()), exposure(view, getList.exposure()), Set.of(getList.frontends()), view),
                viewName, Operation.ViewQuery.ViewMode.LIST, specs);
    }

    private static Operation createForm(TypeElement form, ClassManifest manifest, String service, Create create) {
        var formName = ClassName.get(form);
        var parameters = List.of(new ServiceParameter(ParameterRole.REQUEST, "form", formName));
        return new Operation.ViewCommand(new Operation.Header(
                "create" + form.getSimpleName(), "Create through %s".formatted(form.getSimpleName()),
                new ServiceBinding(service, "create", parameters), new Input(Optional.of(formName), fields(manifest)),
                Result.of(ResultKind.ID),
                Access.of(create.security()), exposure(form, create.exposure()), Set.of(create.frontends()), form),
                formName, Operation.ViewCommand.CommandKind.CREATE);
    }

    private static Optional<Operation> command(
            TypeElement commands,
            String service,
            ExecutableElement method,
            ProcessingEnvironment environment
    ) {
        var create = method.getAnnotation(Create.class);
        var update = method.getAnnotation(Update.class);
        var delete = method.getAnnotation(Delete.class);
        if (create == null && update == null && delete == null) {
            return Optional.empty();
        }
        var kind = create != null ? Operation.ViewCommand.CommandKind.CREATE
                : update != null ? Operation.ViewCommand.CommandKind.UPDATE : Operation.ViewCommand.CommandKind.DELETE;
        var path = create != null ? create.path() : update != null ? "/{id}" + update.path() : delete.path();
        var security = create != null ? create.security() : update != null ? update.security() : delete.security();
        var exposure = create != null ? create.exposure() : update != null ? update.exposure() : delete.exposure();
        var frontends = create != null ? create.frontends() : update != null ? update.frontends() : delete.frontends();
        var pathVariables = new HashSet<>(PathVariables.extractFrom(path));
        var parameters = new ArrayList<ServiceParameter>();
        var body = new ArrayList<VariableManifest>();
        method.getParameters().forEach(parameter -> {
            var name = parameter.getSimpleName().toString();
            var typeName = TypeName.get(parameter.asType());
            if (name.equals("id") && pathVariables.contains("id")) {
                parameters.add(new ServiceParameter(ParameterRole.ID, name, typeName));
            } else if (pathVariables.contains(name)) {
                parameters.add(new ServiceParameter(ParameterRole.KEY, name, typeName));
            } else {
                parameters.add(new ServiceParameter(ParameterRole.REQUEST, name, typeName));
                body.add(VariableManifest.of(parameter, environment));
            }
        });
        var name = method.getSimpleName().toString();
        var returnsValue = method.getReturnType().getKind() != TypeKind.VOID;
        var result = kind == Operation.ViewCommand.CommandKind.CREATE
                ? Result.of(ResultKind.ID)
                : returnsValue
                        ? new Result(ResultKind.AGGREGATE, Optional.of(TypeName.get(method.getReturnType())), false,
                                List.of())
                        : Result.of(ResultKind.NONE);
        var requestType = body.stream().findFirst()
                .map(parameter -> parameter.type().asTypeName())
                .filter(ClassName.class::isInstance)
                .map(ClassName.class::cast);
        var input = body.isEmpty()
                ? Input.none()
                : new Input(requestType, body.stream().map(ViewOperations::field).toList());
        return Optional.of(new Operation.ViewCommand(new Operation.Header(
                name, "Run %s of %s".formatted(name, commands.getSimpleName()),
                new ServiceBinding(service, name, parameters), input, result,
                Access.of(security), exposure(commands, exposure), Set.of(frontends), method),
                ClassName.get(commands), kind));
    }

    private static Optional<TypeElement> aggregateOf(TypeElement view, ProcessingEnvironment environment) {
        return view.getAnnotationMirrors().stream()
                .filter(annotation -> annotation.getAnnotationType().toString().equals(ViewOf.class.getCanonicalName()))
                .findFirst()
                .flatMap(annotation -> environment.getElementUtils().getElementValuesWithDefaults(annotation)
                        .entrySet().stream()
                        .filter(entry -> entry.getKey().getSimpleName().contentEquals("value"))
                        .map(entry -> environment.getTypeUtils().asElement((TypeMirror) entry.getValue().getValue()))
                        .filter(TypeElement.class::isInstance)
                        .map(TypeElement.class::cast)
                        .findFirst());
    }

    private static Optional<TypeElement> commandAggregate(
            TypeMirror type,
            ProcessingEnvironment environment,
            Set<String> visited
    ) {
        if (!(type instanceof DeclaredType declared) || !visited.add(type.toString())) {
            return Optional.empty();
        }
        var element = (TypeElement) declared.asElement();
        if (element.getQualifiedName().contentEquals(ViewCommands.class.getCanonicalName())) {
            return declared.getTypeArguments().size() == 1
                    && environment.getTypeUtils().asElement(declared.getTypeArguments().getFirst())
                    instanceof TypeElement aggregate ? Optional.of(aggregate) : Optional.empty();
        }
        return environment.getTypeUtils().directSupertypes(declared).stream()
                .map(parent -> commandAggregate(parent, environment, visited))
                .flatMap(Optional::stream)
                .findFirst();
    }

    private static Exposure exposure(TypeElement owner, Exposure declared) {
        return ExposureResolver.isPublic(owner, declared) ? Exposure.PUBLIC : Exposure.INTERNAL;
    }

    private static List<OperationField> fields(ClassManifest manifest) {
        return manifest.responseFields().stream().map(ViewOperations::field).toList();
    }

    private static OperationField field(VariableManifest variable) {
        return new OperationField(variable.name(), variable.type().asTypeName(), List.of(),
                variable.getAnnotation(Doc.class)
                        .map(annotation -> annotation.value().value()),
                variable.getAnnotation(Example.class)
                        .map(annotation -> annotation.value().value()));
    }
}
