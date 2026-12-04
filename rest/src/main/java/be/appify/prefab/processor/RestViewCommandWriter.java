package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.operation.ViewOf;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.ViewOperations;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static be.appify.prefab.processor.CaseUtil.toKebabCase;
import static javax.lang.model.element.Modifier.FINAL;
import static javax.lang.model.element.Modifier.PRIVATE;
import static javax.lang.model.element.Modifier.PUBLIC;

/** Generates REST adapters for create forms and view command types. */
final class RestViewCommandWriter {
    private final PrefabContext context;

    RestViewCommandWriter(PrefabContext context) {
        this.context = context;
    }

    void write(ViewOperations view, List<Operation> exposed) {
        var commands = exposed.stream().filter(Operation.ViewCommand.class::isInstance).toList();
        if (commands.isEmpty()) {
            return;
        }
        var source = (TypeElement) view.source();
        if (source.getAnnotation(ViewOf.class) != null) {
            if (source.getAnnotation(GetById.class) == null && source.getAnnotation(GetList.class) == null) {
                writeCreateForm(view, source);
            }
        } else {
            writeCommands(view, source, commands);
        }
    }

    private void writeCreateForm(ViewOperations view, TypeElement source) {
        var environment = context.processingEnvironment();
        var form = ClassManifest.of(source, environment);
        var aggregate = ClassManifest.of(
                environment.getElementUtils().getTypeElement(view.aggregate().canonicalName()), environment);
        var create = source.getAnnotation(Create.class);
        var endpoint = RestEndpointSettings.resolve(source, Create.class);
        if (!endpoint.path().isBlank()) {
            context.logError("[@ViewOf @Create] " + form.simpleName()
                    + ": create forms do not support a custom command path.", source);
            return;
        }
        var serviceType = ClassName.get(form.packageName() + ".application", form.simpleName() + "Service");
        var controller = TypeSpec.classBuilder(form.simpleName() + "Controller")
                .addModifiers(PUBLIC)
                .addAnnotation(RestController.class)
                .addAnnotation(AnnotationSpec.builder(RequestMapping.class)
                        .addMember("path", "$S", basePath(source))
                        .build())
                .addField(serviceType, "service", PRIVATE, FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(PUBLIC)
                        .addParameter(serviceType, "service")
                        .addStatement("this.service = service")
                        .build());
        var method = MethodSpec.methodBuilder("create")
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(endpoint.method(), endpoint.path()))
                .returns(ParameterizedTypeName.get(ResponseEntity.class, Void.class))
                .addParameter(ParameterSpec.builder(TypeName.get(source.asType()), "form")
                        .addAnnotation(RequestBody.class)
                        .addAnnotation(Valid.class)
                        .build())
                .addStatement("var id = service.create(form)")
                .addStatement("return $T.created($T.create($S + id)).build()",
                        ResponseEntity.class, URI.class, "/" + toKebabCase(aggregate.plural()) + "/");
        ControllerUtil.operationAnnotation("Create " + form.simpleName()).ifPresent(method::addAnnotation);
        ControllerUtil.securedAnnotation(create.security()).ifPresent(method::addAnnotation);
        controller.addMethod(method.build());
        new JavaFileWriter(environment, "infrastructure.http")
                .writeFile(form.packageName(), form.simpleName() + "Controller", controller.build());
        new RestViewCommandTestWriter(context).writeForm(source, form, create, endpoint);
    }

    private void writeCommands(ViewOperations view, TypeElement source, List<Operation> exposed) {
        var operations = exposed.stream()
                .map(Operation::source)
                .filter(ExecutableElement.class::isInstance)
                .map(ExecutableElement.class::cast)
                .map(this::commandOperation)
                .flatMap(Optional::stream)
                .toList();
        if (operations.isEmpty()) {
            return;
        }
        operations.stream()
                .collect(Collectors.groupingBy(CommandOperation::mapping))
                .values().stream()
                .filter(group -> group.size() > 1)
                .flatMap(group -> group.stream().skip(1))
                .forEach(operation -> context.logError("[ViewCommands] " + operation.method().getSimpleName()
                        + ": multiple command methods share HTTP method and path " + operation.mapping() + ".",
                        operation.method()));
        var packageName = view.type().packageName();
        var serviceType = ClassName.get(packageName + ".application", source.getSimpleName() + "Service");
        var controllerType = ClassName.get(packageName, source.getSimpleName() + "Controller");
        var controller = TypeSpec.classBuilder(controllerType)
                .addModifiers(PUBLIC)
                .addAnnotation(RestController.class)
                .addAnnotation(Validated.class)
                .addAnnotation(AnnotationSpec.builder(RequestMapping.class)
                        .addMember("path", "$S", basePath(source))
                        .build())
                .addField(serviceType, "service", PRIVATE, FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(PUBLIC)
                        .addParameter(serviceType, "service")
                        .addStatement("this.service = service")
                        .build());
        ControllerUtil.tagAnnotation(source.getSimpleName().toString()).ifPresent(controller::addAnnotation);
        operations.forEach(operation -> controller.addMethod(controllerMethod(operation)));
        new JavaFileWriter(context.processingEnvironment(), "infrastructure.http")
                .writeFile(packageName, controllerType.simpleName(), controller.build());
        new RestViewCommandTestWriter(context).writeCommands(source, operations);
    }

    private Optional<CommandOperation> commandOperation(ExecutableElement method) {
        var create = method.getAnnotation(Create.class);
        var update = method.getAnnotation(Update.class);
        var delete = method.getAnnotation(Delete.class);
        var endpoint = create != null
                ? RestEndpointSettings.resolve(method, Create.class)
                : update != null
                        ? RestEndpointSettings.resolve(method, Update.class)
                        : RestEndpointSettings.resolve(method, Delete.class);
        var path = update != null ? "/{id}" + endpoint.path() : endpoint.path();
        var security = create != null ? create.security() : update != null ? update.security() : delete.security();
        var pathVariables = new HashSet<>(PathVariables.extractFrom(path));
        if (update != null || delete != null) {
            pathVariables.add("id");
        }
        var bodyParameters = method.getParameters().stream()
                .filter(parameter -> !pathVariables.contains(parameter.getSimpleName().toString())).toList();
        if (bodyParameters.size() > 1) {
            context.logError("[ViewCommands] " + method.getSimpleName()
                    + ": at most one body parameter is supported.\n"
                    + "Suggested fix: wrap the values in a request record.", method);
            return Optional.empty();
        }
        var unmapped = pathVariables.stream()
                .filter(name -> method.getParameters().stream()
                        .noneMatch(parameter -> parameter.getSimpleName().contentEquals(name)))
                .toList();
        if (!unmapped.isEmpty()) {
            context.logError("[ViewCommands] " + method.getSimpleName() + ": path variable(s) "
                    + unmapped + " must be method parameters.", method);
            return Optional.empty();
        }
        return Optional.of(new CommandOperation(method, endpoint.method(), path, security, Set.copyOf(pathVariables),
                bodyParameters.stream().map(parameter -> parameter.getSimpleName().toString()).collect(Collectors.toSet()),
                "%s|%s".formatted(endpoint.method(), path)));
    }

    private static MethodSpec controllerMethod(CommandOperation operation) {
        var method = MethodSpec.methodBuilder(operation.method().getSimpleName().toString())
                .addModifiers(PUBLIC)
                .addAnnotation(requestMapping(operation.httpMethod(), operation.path()));
        var returnType = TypeName.get(operation.method().getReturnType());
        var isVoid = operation.method().getReturnType().toString().equals("void");
        method.returns(ParameterizedTypeName.get(
                ClassName.get(ResponseEntity.class), isVoid ? ClassName.get(Void.class) : returnType));
        operation.method().getParameters().forEach(parameter -> {
            var name = parameter.getSimpleName().toString();
            var spec = ParameterSpec.builder(TypeName.get(parameter.asType()), name);
            if (operation.pathVariables().contains(name)) {
                spec.addAnnotation(AnnotationSpec.builder(PathVariable.class).addMember("value", "$S", name).build());
                ControllerUtil.pathParameterAnnotation("Command path parameter " + name).ifPresent(spec::addAnnotation);
            } else if (operation.bodyParameters().contains(name)) {
                spec.addAnnotation(RequestBody.class).addAnnotation(Valid.class);
            }
            method.addParameter(spec.build());
        });
        var args = operation.method().getParameters().stream()
                .map(parameter -> parameter.getSimpleName().toString()).collect(Collectors.joining(", "));
        if (isVoid) {
            method.addStatement("service.$N($L)", operation.method().getSimpleName(), args)
                    .addStatement("return $T.ok().build()", ResponseEntity.class);
        } else {
            method.addStatement("return $T.ok(service.$N($L))", ResponseEntity.class,
                    operation.method().getSimpleName(), args);
        }
        method.addExceptions(operation.method().getThrownTypes().stream().map(TypeName::get).toList());
        ControllerUtil.operationAnnotation(operation.method().getSimpleName().toString()).ifPresent(method::addAnnotation);
        ControllerUtil.securedAnnotation(operation.security()).ifPresent(method::addAnnotation);
        return method.build();
    }

    private static AnnotationSpec requestMapping(String method, String path) {
        return AnnotationSpec.builder(RequestMapping.class)
                .addMember("method", "$T.$N", RequestMethod.class, method)
                .addMember("path", "$S", path)
                .build();
    }

    static String basePath(TypeElement commandType) {
        var plural = org.javalite.common.Inflector.pluralize(commandType.getSimpleName().toString());
        return "/" + toKebabCase(plural);
    }

    record CommandOperation(ExecutableElement method, String httpMethod, String path, Security security,
                            Set<String> pathVariables, Set<String> bodyParameters, String mapping) {
    }
}
