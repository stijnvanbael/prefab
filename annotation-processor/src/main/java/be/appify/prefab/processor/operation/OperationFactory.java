package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.ByReference;
import be.appify.prefab.core.annotations.Computed;
import be.appify.prefab.core.annotations.Doc;
import be.appify.prefab.core.annotations.EventHandler;
import be.appify.prefab.core.annotations.Example;
import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Download;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.core.annotations.operation.Streaming;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.InheritedConstraints;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.TypeManifest;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.ParentBindings;
import be.appify.prefab.processor.rest.ExposureResolver;
import be.appify.prefab.processor.rest.getlist.GetListUtil;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeKind;
import org.springframework.data.annotation.Id;

import static be.appify.prefab.processor.CaseUtil.toPascalCase;
import static org.apache.commons.text.WordUtils.capitalize;
import static org.apache.commons.text.WordUtils.uncapitalize;

/**
 * Derives {@link AggregateOperations}. The rules mirror what the REST plugins generate (which operations exist, which
 * request records and service methods go with them) so that every frontend sees the same surface; the generated
 * names are the contract of the application layer.
 */
final class OperationFactory {
    private static final String VALIDATION_PACKAGE = "jakarta.validation.constraints";
    private static final String PREFAB_VALIDATION_PACKAGE = "be.appify.prefab.core.annotations.validation";

    private final ProcessingEnvironment environment;
    private final TypeElement type;
    private final ClassName aggregate;
    private final String plural;
    private final String simpleName;
    private final String service;
    private final String applicationPackage;
    private final Optional<ParentRef> parent;
    private final Optional<String> tenantField;
    private final List<ClassName> subtypes;
    private final List<AggregateManifest> subtypeManifests;
    private final Set<ExecutableElement> unionCreateConstructors;
    private final AggregateManifest manifest;
    private final PolymorphicAggregateManifest polymorphic;
    private final List<VariableManifest> responseFields;

    OperationFactory(AggregateManifest manifest) {
        this.manifest = manifest;
        this.polymorphic = null;
        this.environment = manifest.processingEnvironment();
        this.type = (TypeElement) manifest.element();
        this.aggregate = ClassName.get(manifest.packageName(), manifest.simpleName());
        this.plural = manifest.plural();
        this.simpleName = manifest.simpleName();
        this.service = simpleName + "Service";
        this.applicationPackage = manifest.packageName() + ".application";
        this.parent = manifest.parent().flatMap(OperationFactory::parentRef);
        this.tenantField = manifest.tenantIdField().map(VariableManifest::name);
        this.subtypes = List.of();
        this.subtypeManifests = List.of();
        this.unionCreateConstructors = Set.of();
        this.responseFields = manifest.responseFields();
    }

    OperationFactory(PolymorphicAggregateManifest polymorphic) {
        this.manifest = null;
        this.polymorphic = polymorphic;
        this.environment = polymorphic.processingEnvironment();
        this.type = (TypeElement) polymorphic.type().asElement();
        this.aggregate = ClassName.get(polymorphic.packageName(), polymorphic.simpleName());
        this.plural = polymorphic.plural();
        this.simpleName = polymorphic.simpleName();
        this.service = simpleName + "Service";
        this.applicationPackage = polymorphic.packageName() + ".application";
        this.parent = polymorphic.parent().flatMap(OperationFactory::parentRef);
        this.tenantField = Optional.empty();
        this.subtypeManifests = polymorphic.subtypes();
        var creates = subtypeManifests.stream()
                .flatMap(subtype -> subtype.constructorsWith(Create.class).stream()
                        .filter(candidate -> pairedUpdate(subtype, candidate).isEmpty())
                        .limit(1)
                        .map(candidate -> Map.entry(subtype, candidate)))
                .toList();
        this.unionCreateConstructors = RequestGroups.groupCreates(creates).values().stream()
                .filter(RequestGroups::usesCreateUnion)
                .flatMap(List::stream)
                .map(Map.Entry::getValue)
                .collect(Collectors.toUnmodifiableSet());
        this.subtypes = subtypeManifests.stream()
                .map(subtype -> ClassName.get(subtype.packageName(), subtype.simpleName()))
                .toList();
        this.responseFields = polymorphic.commonFields().stream()
                .filter(field -> !field.omittedFromResponses())
                .toList();
    }

    AggregateOperations operations() {
        var operations = new ArrayList<Operation>();
        if (polymorphic == null) {
            operations.addAll(creates(manifest));
        } else {
            subtypeManifests.forEach(subtype -> operations.addAll(creates(subtype)));
        }
        getById().ifPresent(operations::add);
        getList().ifPresent(operations::add);
        if (polymorphic == null) {
            operations.addAll(updates(manifest));
        } else {
            subtypeManifests.forEach(subtype -> operations.addAll(updates(subtype)));
        }
        operations.addAll(deletes());
        if (polymorphic == null) {
            operations.addAll(downloads());
            operations.addAll(streams());
            operations.addAll(autocompletes());
        }
        return new AggregateOperations(aggregate, plural, AggregateOperations.declaredOn(type), parent, tenantField,
                subtypes, operations, aggregateShape(), type);
    }

    private AggregateShape aggregateShape() {
        if (polymorphic == null) {
            return shapeOf(manifest, resultFields());
        }
        var fields = polymorphic.commonFields().stream().map(OperationFactory::field).toList();
        var responseFields = this.responseFields.stream().map(OperationFactory::field).toList();
        return new AggregateShape(
                aggregate,
                fields,
                responseFields,
                polymorphic.commonFields().stream()
                        .filter(field -> field.hasAnnotation(Id.class))
                        .map(VariableManifest::name)
                        .findFirst(),
                false,
                doc(type),
                subtypeManifests.stream()
                                        .map(subtype -> shapeOf(subtype, resultFields(subtype)))
                                        .toList());
    }

    private AggregateShape shapeOf(
            AggregateManifest aggregateManifest,
            List<OperationField> responseFields
    ) {
        var fields = aggregateManifest.fields().stream().map(OperationFactory::field).toList();
        return new AggregateShape(
                ClassName.get(aggregateManifest.packageName(), aggregateManifest.simpleName()),
                fields,
                responseFields,
                aggregateManifest.idField().map(VariableManifest::name),
                aggregateManifest.isAsyncCommit(),
                doc((TypeElement) aggregateManifest.element()),
                List.of());
    }

    private Optional<String> doc(TypeElement element) {
        return Optional.ofNullable(element.getAnnotation(Doc.class)).map(Doc::value);
    }

    // ---- creates ----

    private List<Operation> creates(AggregateManifest owner) {
        var ownerType = polymorphic == null ? (TypeElement) owner.element() : type;
        var asyncFactories = owner.staticMethodsWith(Create.class).stream()
                .filter(factory -> owner.isAsyncCommit() || factory.getAnnotationsByType(AsyncCommit.class).length > 0)
                .toList();
        if (!asyncFactories.isEmpty()) {
            return asyncFactories.stream().map(factory -> asyncCreate(owner, ownerType, factory)).toList();
        }
        return owner.constructorsWith(Create.class).stream()
                .map(constructor -> create(owner, ownerType, constructor))
                .toList();
    }

    private Operation create(AggregateManifest owner, TypeElement ownerType, ExecutableElement constructor) {
        var create = constructor.getAnnotation(Create.class);
        var paired = pairedUpdate(owner, constructor);
        var serviceKeys = paired.map(update -> CreateOrUpdateBinding.keys(constructor, update, parentFieldName(owner)))
                .orElseGet(() -> ServiceKeys.names(constructor));
        var lookupKey = paired.map(ignored ->
                constructor.getAnnotation(CreateOrUpdate.class).lookupKey());
        var subtype = subtypeOf(owner);
        var leaf = leafName(owner.simpleName());
        var union = paired.isEmpty() && unionCreateConstructors.contains(constructor);
        var requestName = polymorphic == null
                ? "Create%sRequest".formatted(owner.simpleName())
                : "Create%sRequest".formatted(leaf);
        var body = bodyParameters(owner, constructor, serviceKeys);
        var parameters = new ArrayList<ServiceParameter>();
        parentParameter(owner).ifPresent(parameters::add);
        lookupKey.ifPresent(name -> parameters.add(key(name)));
        if (paired.isPresent()) {
            CreateOrUpdateBinding.additionalKeys(constructor, paired.orElseThrow(), parentFieldName(owner))
                    .forEach(name -> parameters.add(key(name)));
        } else {
            keys(constructor, serviceKeys).forEach(name -> parameters.add(key(name)));
        }
        var requestType = union
                ? ClassName.get(applicationPackage, "Create%sRequest".formatted(simpleName), requestName)
                : ClassName.get(applicationPackage, requestName);
        var input = input(requestType, body);
        input.type().ifPresent(request -> parameters.add(request(request)));
        var method = polymorphic == null ? "create" : "create" + leaf;
        var header = header(
                "create" + (polymorphic == null ? "" : leaf),
                "Create a " + leaf,
                binding(method, parameters),
                input,
                Result.of(ResultKind.ID),
                create.security(), ownerType, create.exposure(), create.frontends(), constructor);
        var pairedUpdate = paired.map(update -> {
            var updateHeader = update(owner, ownerType, update).header();
            return new Operation.PairedUpdate(
                    updateHeader.name(),
                    updateHeader.service().parameters(),
                    updateHeader.input(),
                    updateHeader.access(),
                    updateHeader.exposure(),
                    updateHeader.frontends(),
                    updateHeader.source()
            );
        });
        return new Operation.Create(header, subtype, lookupKey, pairedUpdate);
    }

    private Operation asyncCreate(AggregateManifest owner, TypeElement ownerType, ExecutableElement factory) {
        var create = factory.getAnnotation(Create.class);
        var serviceKeys = ServiceKeys.names(factory);
        var name = factory.getSimpleName().toString();
        var parameters = new ArrayList<ServiceParameter>();
        parentParameter(owner).ifPresent(parameters::add);
        keys(factory, serviceKeys).forEach(key -> parameters.add(key(key)));
        var input = input(capitalize(name) + "Request", bodyParameters(owner, factory, serviceKeys));
        input.type().ifPresent(request -> parameters.add(request(request)));
        return new Operation.AsyncCreate(header(
                name, "Create a %s asynchronously through %s".formatted(owner.simpleName(), name),
                binding(name, parameters), input, Result.of(ResultKind.ACCEPTED),
                create.security(), ownerType, create.exposure(), create.frontends(), factory));
    }

    private Optional<ExecutableElement> pairedUpdate(AggregateManifest owner, ExecutableElement createElement) {
        return CreateOrUpdateBinding.updateOf(owner, createElement);
    }

    private List<VariableManifest> bodyParameters(
            AggregateManifest owner,
            ExecutableElement executable,
            Set<String> pathVariables
    ) {
        var parentName = parentFieldName(owner);
        return executable.getParameters().stream()
                .map(parameter -> VariableManifest.of(parameter, environment))
                .filter(parameter -> parentName.map(name -> !name.equals(parameter.name())).orElse(true))
                .filter(parameter -> !pathVariables.contains(parameter.name()))
                .toList();
    }

    private static List<String> keys(ExecutableElement executable, Set<String> pathVariables) {
        return executable.getParameters().stream()
                .map(parameter -> parameter.getSimpleName().toString())
                .filter(pathVariables::contains)
                .toList();
    }

    // ---- updates ----

    private List<Operation> updates(AggregateManifest owner) {
        var ownerType = polymorphic == null ? (TypeElement) owner.element() : type;
        return owner.methodsWith(Update.class).stream()
                .filter(method -> !isPairedWithCreate(owner, method))
                .map(method -> update(owner, ownerType, method))
                .toList();
    }

    private boolean isPairedWithCreate(AggregateManifest owner, ExecutableElement method) {
        return owner.constructorsWith(Create.class).stream()
                .anyMatch(constructor -> pairedUpdate(owner, constructor).filter(method::equals).isPresent());
    }

    private Operation update(AggregateManifest owner, TypeElement ownerType, ExecutableElement method) {
        var update = method.getAnnotationsByType(Update.class)[0];
        var command = method.getSimpleName().toString();
        var serviceKeys = ServiceKeys.names(method);
        var parameters = new ArrayList<ServiceParameter>();
        parameters.add(new ServiceParameter(ParameterRole.ID, "id", ClassName.get(String.class)));
        keys(method, serviceKeys).forEach(key -> parameters.add(key(key)));
        var parentName = parentFieldName(owner);
        var body = method.getParameters().stream()
                .map(parameter -> VariableManifest.of(parameter, environment))
                .filter(parameter -> parentName.map(name -> !name.equals(parameter.name())).orElse(true))
                .filter(parameter -> !serviceKeys.contains(parameter.name()))
                .toList();
        var requestName = "%s%sRequest".formatted(
                polymorphic == null ? owner.simpleName() : leafName(owner.simpleName()), capitalize(command));
        var input = input(requestName, body);
        input.type().ifPresent(request -> parameters.add(request(request)));
        var serviceMethod = polymorphic == null ? command : uncapitalize(leafName(owner.simpleName()) + capitalize(command));
        var header = header(command, "Apply %s to a %s".formatted(command, leafName(owner.simpleName())),
                binding(serviceMethod, parameters), input, aggregateResult(true),
                update.security(), ownerType, update.exposure(), update.frontends(), method);
        var async = owner.isAsyncCommit() || method.getAnnotationsByType(AsyncCommit.class).length > 0;
        return async
                ? new Operation.AsyncUpdate(header, command, subtypeOf(owner))
                : new Operation.Update(header, command, subtypeOf(owner));
    }

    // ---- reads and deletes ----

    private Optional<Operation> getById() {
        return Optional.ofNullable(type.getAnnotation(GetById.class)).map(getById -> new Operation.GetById(header(
                "getById", "Get a %s by id".formatted(simpleName),
                binding("getById", List.of(id())), Input.none(), aggregateResult(true),
                getById.security(), type, getById.exposure(), getById.frontends(), type)));
    }

    private Optional<Operation> getList() {
        return Optional.ofNullable(type.getAnnotation(GetList.class)).map(getList -> {
            var filters = polymorphic == null ? GetListUtil.filterPropertiesOf(manifest) : List.<GetListUtil.FilterManifest>of();
            var queryType = ClassName.get(applicationPackage, simpleName + "Query");
            var fields = new ArrayList<OperationField>();
            parent.ifPresent(ref -> fields.add(new OperationField(ref.idParameter(), ClassName.get(String.class),
                    List.of(), Optional.empty(), Optional.empty())));
            filters.stream()
                    .map(filter -> new OperationField(filter.parameterName(),
                            GetListUtil.filterParameterType(filter), List.of(),
                            doc(filter.field()), example(filter.field())))
                    .forEach(fields::add);
            var specs = filters.stream()
                    .map(filter -> new FilterSpec(filter.parameterName(), GetListUtil.filterParameterType(filter),
                            filter.operator(), filter.ignoreCase()))
                    .toList();
            var sort = Stream.of(getList.sorted())
                    .map(order -> new SortSpec(order.property(), order.direction() == SortOrder.Direction.DESCENDING))
                    .toList();
            var header = header("getList", "List %s records".formatted(simpleName),
                    binding("getList", List.of(new ServiceParameter(ParameterRole.QUERY, "query", queryType))),
                    new Input(Optional.of(queryType), fields),
                    new Result(ResultKind.PAGE, Optional.of(aggregate), false, resultFields()),
                    getList.security(), type, getList.exposure(), getList.frontends(), type);
            return new Operation.GetList(header, specs, sort);
        });
    }

    private List<Operation> deletes() {
        var typeDelete = Optional.ofNullable(type.getAnnotation(Delete.class));
        if (typeDelete.isPresent()) {
            var delete = typeDelete.get();
            return List.of(new Operation.Delete(deleteHeader(delete, type), Optional.empty()));
        }
        if (polymorphic != null) {
            return List.of();
        }
        return manifest.methodsWith(Delete.class).stream()
                .findFirst()
                .map(method -> {
                    var delete = method.getAnnotation(Delete.class);
                    return (Operation) new Operation.Delete(deleteHeader(delete, method),
                            Optional.of(method.getSimpleName().toString()));
                })
                .stream().toList();
    }

    private Operation.Header deleteHeader(Delete delete, Element source) {
        return header("delete", "Delete a " + simpleName, binding("delete", List.of(id())), Input.none(),
                Result.of(ResultKind.NONE), delete.security(), type, delete.exposure(), delete.frontends(), source);
    }

    // ---- binary, streaming, autocomplete ----

    private List<Operation> downloads() {
        return manifest.fields().stream()
                .filter(field -> field.type().is(Binary.class))
                .flatMap(field -> field.getAnnotation(Download.class).stream().map(annotation -> {
                    var download = annotation.value();
                    var name = "download" + capitalize(field.name());
                    return (Operation) new Operation.Download(header(
                            name, "Download the %s of a %s".formatted(field.name(), simpleName),
                            binding("getById", List.of(id())), Input.none(),
                            new Result(ResultKind.BINARY, Optional.of(ClassName.get(Binary.class)), true, List.of()),
                            download.security(), type, Exposure.INHERIT, download.frontends(), field.element()),
                            field.name());
                }))
                .toList();
    }

    private List<Operation> streams() {
        var streamMethods = type.getEnclosedElements().stream()
                .filter(element -> element.getKind() == ElementKind.METHOD)
                .filter(element -> element.getModifiers().contains(Modifier.PUBLIC))
                .filter(element -> !element.getModifiers().contains(Modifier.STATIC))
                .map(ExecutableElement.class::cast)
                .filter(method -> method.getAnnotation(Streaming.class) != null)
                .toList();
        var operations = new ArrayList<Operation>();
        streamMethods.stream()
                .filter(method -> method.getAnnotation(EventHandler.class) == null
                        && method.getAnnotation(ByReference.class) == null)
                .filter(method -> method.getReturnType().getKind() != TypeKind.VOID)
                .flatMap(method -> pullElementType(method).stream().map(element -> pull(method, element)))
                .forEach(operations::add);
        streamMethods.stream()
                .filter(method -> method.getAnnotation(EventHandler.class) != null
                        && method.getAnnotation(ByReference.class) != null)
                .findFirst()
                .map(this::push)
                .ifPresent(operations::add);
        return operations;
    }

    private Optional<TypeName> pullElementType(ExecutableElement method) {
        var returnType = TypeManifest.of(method.getReturnType(), environment);
        var qualified = returnType.packageName() + "." + returnType.simpleName();
        if (!qualified.equals("java.util.stream.Stream") && !qualified.equals("reactor.core.publisher.Flux")) {
            return Optional.empty();
        }
        var element = returnType.parameters().isEmpty() ? returnType : returnType.parameters().getFirst();
        return Optional.of(element.asTypeName());
    }

    private Operation pull(ExecutableElement method, TypeName element) {
        var streaming = method.getAnnotation(Streaming.class);
        var name = method.getSimpleName().toString();
        return new Operation.Streaming(header(
                name, "Stream %s of a %s".formatted(name, simpleName),
                binding("getById", List.of(id())), Input.none(),
                new Result(ResultKind.STREAM, Optional.of(element), false, List.of()),
                streaming.security(), type, Exposure.INHERIT, streaming.frontends(), method),
                Operation.Streaming.StreamMode.PULL, name, streaming.event(), "", Optional.empty());
    }

    private Operation push(ExecutableElement method) {
        var streaming = method.getAnnotation(Streaming.class);
        var name = method.getSimpleName().toString();
        var eventType = method.getParameters().isEmpty()
                ? (TypeName) ClassName.get(Object.class)
                : TypeManifest.of(method.getParameters().getFirst().asType(), environment).asTypeName();
        return new Operation.Streaming(header(
                name, "Follow the events of a %s".formatted(simpleName),
                binding("getById", List.of(id())), Input.none(),
                new Result(ResultKind.STREAM, Optional.of(eventType), false, List.of()),
                streaming.security(), type, Exposure.INHERIT, streaming.frontends(), method),
                Operation.Streaming.StreamMode.PUSH, name, streaming.event(), streaming.terminal(),
                Optional.of(ClassName.get(applicationPackage, simpleName + "StreamPublisher")));
    }

    private List<Operation> autocompletes() {
        return manifest.fields().stream()
                .flatMap(field -> field.getAnnotation(Autocomplete.class).stream().map(annotation -> {
                    var autocomplete = annotation.value();
                    var name = "autocompleteBy" + toPascalCase(field.name());
                    var parameters = List.of(
                            new ServiceParameter(ParameterRole.FILTER, "query", ClassName.get(String.class)),
                            new ServiceParameter(ParameterRole.PAGE, "page", TypeName.INT),
                            new ServiceParameter(ParameterRole.PAGE, "limit", TypeName.INT));
                    var result = new Result(ResultKind.AUTOCOMPLETE,
                            Optional.of(ParameterizedTypeName.get(ClassName.get(List.class), ClassName.get(String.class))),
                            false, List.of());
                    return (Operation) new Operation.Autocomplete(header(
                            name, "Suggest values of %s of a %s".formatted(field.name(), simpleName),
                            binding(name, parameters), Input.none(), result,
                            autocomplete.security(), type, Exposure.INHERIT, autocomplete.frontends(),
                            field.element()),
                            field.name(), autocomplete.scanMode(), autocomplete.matchStrategy(), autocomplete.limit());
                }))
                .toList();
    }

    // ---- shared building blocks ----

    private Operation.Header header(
            String name,
            String description,
            ServiceBinding binding,
            Input input,
            Result result,
            Security security,
            TypeElement exposureOwner,
            Exposure exposure,
            String[] frontends,
            Element source
    ) {
        var resolved = ExposureResolver.isPublic(exposureOwner, exposure) ? Exposure.PUBLIC : Exposure.INTERNAL;
        return new Operation.Header(name, description, binding, input, result, Access.of(security), resolved,
                Set.of(frontends), source);
    }

    private ServiceBinding binding(String method, List<ServiceParameter> parameters) {
        return new ServiceBinding(service, method, parameters);
    }

    private static ServiceParameter id() {
        return new ServiceParameter(ParameterRole.ID, "id", ClassName.get(String.class));
    }

    private static ServiceParameter key(String name) {
        return new ServiceParameter(ParameterRole.KEY, name, ClassName.get(String.class));
    }

    private static ServiceParameter request(ClassName type) {
        return new ServiceParameter(ParameterRole.REQUEST, "request", type);
    }

    private Optional<ServiceParameter> parentParameter(AggregateManifest owner) {
        return parentFieldName(owner)
                .map(name -> new ServiceParameter(ParameterRole.PARENT_ID, name + "Id", ClassName.get(String.class)));
    }

    private Optional<String> parentFieldName(AggregateManifest owner) {
        return owner.parent().filter(parent -> !parent.type().parameters().isEmpty()).map(VariableManifest::name);
    }

    private Input input(String requestName, List<VariableManifest> fields) {
        return input(ClassName.get(applicationPackage, requestName), fields);
    }

    private Input input(ClassName requestType, List<VariableManifest> fields) {
        if (fields.isEmpty()) {
            return Input.none();
        }
        return new Input(Optional.of(requestType),
                fields.stream().map(OperationFactory::field).toList());
    }

    private Result aggregateResult(boolean optional) {
        return new Result(ResultKind.AGGREGATE, Optional.of(aggregate), optional, resultFields());
    }

    private List<OperationField> resultFields() {
        return polymorphic == null
                ? resultFields(manifest)
                : responseFields.stream().map(OperationFactory::field).toList();
    }

    private List<OperationField> resultFields(AggregateManifest owner) {
        var fields = owner.responseFields().stream().map(OperationFactory::field);
        var computed = owner.methodsWith(Computed.class).stream()
                .map(method -> new OperationField(method.getSimpleName().toString(),
                        TypeManifest.of(method.getReturnType(), environment).asTypeName(),
                        List.of(), Optional.empty(), Optional.empty()));
        return Stream.concat(fields, computed).toList();
    }

    private static OperationField field(VariableManifest variable) {
        var constraints = InheritedConstraints.effectiveAnnotations(variable).stream()
                .filter(annotation -> isConstraint(annotation.type().packageName()))
                .map(annotation -> (AnnotationSpec) annotation.asSpec())
                .toList();
        return new OperationField(variable.name(), variable.type().asTypeName(), constraints,
                doc(variable), example(variable));
    }

    private static boolean isConstraint(String packageName) {
        return packageName.equals(VALIDATION_PACKAGE) || packageName.equals(PREFAB_VALIDATION_PACKAGE);
    }

    private static Optional<String> doc(VariableManifest variable) {
        return variable.getAnnotation(Doc.class).map(annotation -> annotation.value().value());
    }

    private static Optional<String> example(VariableManifest variable) {
        return variable.getAnnotation(Example.class).map(annotation -> annotation.value().value());
    }

    private Optional<ClassName> subtypeOf(AggregateManifest owner) {
        return polymorphic == null
                ? Optional.empty()
                : Optional.of(ClassName.get(owner.packageName(), owner.simpleName()));
    }

    private static Optional<ParentRef> parentRef(VariableManifest parent) {
        if (parent.type().parameters().isEmpty()) {
            return Optional.empty();
        }
        var parentType = parent.type().parameters().getFirst();
        return Optional.of(new ParentRef(parent.name(), uncapitalize(parent.name()) + "Id",
                ParentBindings.idParameter(parent),
                ClassName.get(parentType.packageName(), parentType.simpleName()), parentType.plural()));
    }

    private static String leafName(String simpleName) {
        var dot = simpleName.lastIndexOf('.');
        return dot >= 0 ? simpleName.substring(dot + 1) : simpleName;
    }
}
