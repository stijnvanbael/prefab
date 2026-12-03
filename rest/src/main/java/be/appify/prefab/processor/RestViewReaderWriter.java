package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.ViewOperations;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import be.appify.prefab.processor.rest.getlist.GetListUtil;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeSpec;
import java.security.Principal;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import javax.lang.model.element.TypeElement;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.SortDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import static be.appify.prefab.processor.CaseUtil.toKebabCase;
import static javax.lang.model.element.Modifier.FINAL;
import static javax.lang.model.element.Modifier.PRIVATE;
import static javax.lang.model.element.Modifier.PUBLIC;

/** Generates the REST adapter for read operations of a view. */
final class RestViewReaderWriter {
    private final PrefabContext context;

    RestViewReaderWriter(PrefabContext context) {
        this.context = context;
    }

    void write(ViewOperations operations, List<Operation> exposed) {
        var byId = contains(exposed, Operation.ViewQuery.ViewMode.BY_ID);
        var list = contains(exposed, Operation.ViewQuery.ViewMode.LIST);
        if (!byId && !list) {
            return;
        }
        var source = (TypeElement) operations.source();
        var environment = context.processingEnvironment();
        var view = ClassManifest.of(source, environment);
        var aggregateElement = environment.getElementUtils().getTypeElement(operations.aggregate().canonicalName());
        var aggregate = ClassManifest.of(aggregateElement, environment);
        var getById = byId ? source.getAnnotation(GetById.class) : null;
        var getList = list ? source.getAnnotation(GetList.class) : null;
        var filters = getList == null ? List.<GetListUtil.FilterManifest>of()
                : GetListUtil.filterPropertiesOf(aggregate);
        var model = new ReadView(source, view, getById, getList, filters);
        writeController(model);
        new RestViewReaderTestWriter(context).write(model);
    }

    private static boolean contains(List<Operation> operations, Operation.ViewQuery.ViewMode mode) {
        return operations.stream()
                .anyMatch(operation -> operation instanceof Operation.ViewQuery query && query.mode() == mode);
    }

    private void writeController(ReadView model) {
        var view = model.view();
        var serviceType = ClassName.get(view.packageName() + ".application", view.simpleName() + "Service");
        var controllerType = view.simpleName() + "Controller";
        var type = TypeSpec.classBuilder(controllerType)
                .addModifiers(PUBLIC)
                .addAnnotation(RestController.class)
                .addAnnotation(AnnotationSpec.builder(RequestMapping.class)
                        .addMember("path", "$S", basePath(view))
                        .build())
                .addField(serviceType, "service", PRIVATE, FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(PUBLIC)
                        .addParameter(serviceType, "service")
                        .addStatement("this.service = service")
                        .build());
        ControllerUtil.tagAnnotation(view.simpleName()).ifPresent(type::addAnnotation);
        if (model.getById() != null) {
            var endpoint = RestEndpointSettings.resolve(model.source(), GetById.class);
            var id = ParameterSpec.builder(String.class, "id").addAnnotation(PathVariable.class);
            ControllerUtil.pathParameterAnnotation("The " + view.simpleName() + " ID").ifPresent(id::addAnnotation);
            var method = MethodSpec.methodBuilder("getById")
                    .addModifiers(PUBLIC)
                    .addAnnotation(requestMapping(endpoint))
                    .returns(ParameterizedTypeName.get(ClassName.get(ResponseEntity.class), view.type().asTypeName()))
                    .addParameter(id.build())
                    .addParameter(Principal.class, "principal")
                    .addStatement("return service.getById(id, principal).map($T::ok).orElse($T.notFound().build())",
                            ResponseEntity.class, ResponseEntity.class);
            ControllerUtil.operationAnnotation("Get " + view.simpleName() + " by ID").ifPresent(method::addAnnotation);
            ControllerUtil.securedAnnotation(model.getById().security()).ifPresent(method::addAnnotation);
            type.addMethod(method.build());
        }
        if (model.getList() != null) {
            var endpoint = RestEndpointSettings.resolve(model.source(), GetList.class);
            var method = MethodSpec.methodBuilder("getList")
                    .addModifiers(PUBLIC)
                    .addAnnotation(requestMapping(endpoint))
                    .returns(ParameterizedTypeName.get(
                            ClassName.get(ResponseEntity.class),
                            ParameterizedTypeName.get(ClassName.get(PagedModel.class), view.type().asTypeName())))
                    .addParameter(pageableParameter(model.getList()))
                    .addParameter(Principal.class, "principal")
                    .addParameters(model.filters().stream()
                            .map(filter -> ParameterSpec.builder(
                                    GetListUtil.filterParameterType(filter), filter.parameterName()).build())
                            .toList())
                    .addStatement("return $T.ok(new $T(service.getList(pageable, principal$L)))",
                            ResponseEntity.class, PagedModel.class,
                            model.filters().stream().map(filter -> ", " + filter.parameterName())
                                    .collect(Collectors.joining()));
            ControllerUtil.operationAnnotation("List " + view.plural()).ifPresent(method::addAnnotation);
            ControllerUtil.securedAnnotation(model.getList().security()).ifPresent(method::addAnnotation);
            type.addMethod(method.build());
        }
        new JavaFileWriter(context.processingEnvironment(), "infrastructure.http")
                .writeFile(view.packageName(), controllerType, type.build());
    }

    private static AnnotationSpec requestMapping(RestEndpointSettings.Settings endpoint) {
        return AnnotationSpec.builder(RequestMapping.class)
                .addMember("method", "$T.$N", RequestMethod.class, endpoint.method())
                .addMember("path", "$S", endpoint.path())
                .build();
    }

    private static ParameterSpec pageableParameter(GetList getList) {
        var parameter = ParameterSpec.builder(Pageable.class, "pageable");
        var sortDefaults = Arrays.stream(getList.sorted())
                .map(order -> AnnotationSpec.builder(SortDefault.class)
                        .addMember("sort", "$S", order.property())
                        .addMember("direction", "$T.$L", Sort.Direction.class,
                                order.direction() == SortOrder.Direction.ASCENDING ? "ASC" : "DESC")
                        .build())
                .toList();
        if (!sortDefaults.isEmpty()) {
            parameter.addAnnotation(AnnotationSpec.builder(SortDefault.SortDefaults.class)
                    .addMember("value", "{$L}", sortDefaults.stream()
                            .map(annotation -> CodeBlock.of("$L", annotation))
                            .collect(CodeBlock.joining(", ")))
                    .build());
        }
        return parameter.build();
    }

    static String basePath(ClassManifest view) {
        return "/" + toKebabCase(view.plural());
    }

    record ReadView(TypeElement source, ClassManifest view, GetById getById, GetList getList,
                    List<GetListUtil.FilterManifest> filters) {
    }
}
