package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.view.ViewCommands;
import be.appify.prefab.processor.operation.ViewOperations;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static javax.lang.model.element.Modifier.PRIVATE;
import static javax.lang.model.element.Modifier.PUBLIC;

/** Generates application services for annotated methods on {@link ViewCommands} components. */
final class ViewCommandWriter {
    private static final String COMMANDS_TYPE = ViewCommands.class.getCanonicalName();

    private final Set<String> writtenCommandTypes = new HashSet<>();
    private final List<ViewOperations> written = new ArrayList<>();

    List<ViewOperations> drainWritten() {
        var drained = List.copyOf(written);
        written.clear();
        return drained;
    }

    void writeCommands(PrefabContext context, RoundEnvironment roundEnvironment) {
        roundEnvironment.getRootElements().stream()
                .filter(TypeElement.class::isInstance)
                .map(TypeElement.class::cast)
                .filter(type -> !type.getKind().isInterface() && !type.getModifiers().contains(Modifier.ABSTRACT))
                .filter(type -> writtenCommandTypes.add(type.getQualifiedName().toString()))
                .forEach(type -> commandAggregate(context, type)
                        .ifPresent(aggregate -> writeCommandsFor(context, type, aggregate)));
    }

    boolean writeCreateForm(
            PrefabContext context,
            TypeElement formType,
            TypeElement aggregateType,
            Create create
    ) {
        var processingEnvironment = context.processingEnvironment();
        var aggregate = ClassManifest.of(aggregateType, processingEnvironment);
        var form = ClassManifest.of(formType, processingEnvironment);
        var requestTypeName = aggregate.packageName() + ".application.Create" + aggregate.simpleName() + "Request";
        var hasToRequest = formType.getEnclosedElements().stream()
                .filter(ExecutableElement.class::isInstance)
                .map(ExecutableElement.class::cast)
                .anyMatch(method -> method.getKind() == ElementKind.METHOD
                        && method.getSimpleName().contentEquals("toRequest")
                        && method.getModifiers().contains(Modifier.PUBLIC)
                        && method.getParameters().isEmpty()
                        && method.getReturnType().getKind() != javax.lang.model.type.TypeKind.VOID);
        var createConstructors = aggregateType.getEnclosedElements().stream()
                .filter(ExecutableElement.class::isInstance)
                .map(ExecutableElement.class::cast)
                .filter(constructor -> constructor.getKind() == ElementKind.CONSTRUCTOR)
                .filter(constructor -> constructor.getAnnotation(Create.class) != null)
                .filter(constructor -> !constructor.getParameters().isEmpty())
                .toList();
        var isSupported = form.type().isRecord()
                && aggregate.parent().isEmpty()
                && createConstructors.size() == 1
                && hasToRequest;
        if (!isSupported) {
            context.logError("[@ViewOf @Create] " + form.simpleName()
                    + ": create forms require a record with a public toRequest() method returning "
                    + requestTypeName + ", an aggregate with one request-based @Create constructor, "
                    + "and no aggregate parent.", formType);
            return false;
        }

        var serviceType = ClassName.get(form.packageName() + ".application", form.simpleName() + "Service");
        var aggregateServiceType = ClassName.get(aggregate.packageName() + ".application",
                aggregate.simpleName() + "Service");
        var service = TypeSpec.classBuilder(serviceType)
                .addModifiers(PUBLIC)
                .addAnnotation(Component.class)
                .addAnnotation(Transactional.class)
                .addField(aggregateServiceType, "aggregateService", PRIVATE, Modifier.FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(PUBLIC)
                        .addParameter(aggregateServiceType, "aggregateService")
                        .addStatement("this.aggregateService = aggregateService")
                        .build())
                .addMethod(MethodSpec.methodBuilder("create")
                        .addModifiers(PUBLIC)
                        .returns(String.class)
                        .addParameter(TypeName.get(formType.asType()), "form")
                        .addStatement("return aggregateService.create(form.toRequest())")
                        .build());
        new JavaFileWriter(context.processingEnvironment(), "application")
                .writeFile(form.packageName(), serviceType.simpleName(), service.build());
        return true;
    }

    private java.util.Optional<TypeElement> commandAggregate(PrefabContext context, TypeElement type) {
        return commandAggregate(context, type.asType(), new HashSet<>());
    }

    private java.util.Optional<TypeElement> commandAggregate(
            PrefabContext context,
            TypeMirror type,
            Set<String> visited
    ) {
        if (!(type instanceof DeclaredType declared) || !visited.add(type.toString())) {
            return java.util.Optional.empty();
        }
        var element = (TypeElement) declared.asElement();
        if (element.getQualifiedName().contentEquals(COMMANDS_TYPE)) {
            if (declared.getTypeArguments().size() != 1) {
                return java.util.Optional.empty();
            }
            var aggregate = context.processingEnvironment().getTypeUtils()
                    .asElement(declared.getTypeArguments().getFirst());
            return aggregate instanceof TypeElement aggregateType
                    ? java.util.Optional.of(aggregateType)
                    : java.util.Optional.empty();
        }
        return context.processingEnvironment().getTypeUtils().directSupertypes(declared).stream()
                .map(parent -> commandAggregate(context, parent, visited))
                .flatMap(java.util.Optional::stream)
                .findFirst();
    }

    private void writeCommandsFor(PrefabContext context, TypeElement commandType, TypeElement aggregateType) {
        if (aggregateType.getAnnotation(be.appify.prefab.core.annotations.Aggregate.class) == null) {
            context.logError("[ViewCommands] " + commandType.getSimpleName()
                    + ": generic type must be an @Aggregate.\n"
                    + "Suggested fix: implement ViewCommands<YourAggregate>.", commandType);
            return;
        }
        var operations = commandType.getEnclosedElements().stream()
                .filter(ExecutableElement.class::isInstance)
                .map(ExecutableElement.class::cast)
                .filter(method -> method.getKind() == ElementKind.METHOD)
                .filter(method -> method.getModifiers().contains(Modifier.PUBLIC))
                .filter(method -> isCommandMethod(context, method))
                .toList();
        if (operations.isEmpty()) {
            return;
        }
        writeService(context, commandType, operations);
        written.add(ViewOperations.ofCommands(commandType, context.processingEnvironment()));
    }

    private static boolean isCommandMethod(PrefabContext context, ExecutableElement method) {
        var create = method.getAnnotation(Create.class);
        var update = method.getAnnotation(Update.class);
        var delete = method.getAnnotation(Delete.class);
        var count = (create == null ? 0 : 1) + (update == null ? 0 : 1) + (delete == null ? 0 : 1);
        if (count == 0) {
            return false;
        }
        if (count > 1 || method.getModifiers().contains(Modifier.STATIC)) {
            context.logError("[ViewCommands] " + method.getSimpleName()
                    + ": declare exactly one of @Create, @Update, or @Delete on a public instance method.",
                    method);
            return false;
        }
        return true;
    }

    private void writeService(PrefabContext context, TypeElement commandType, List<ExecutableElement> operations) {
        var serviceType = ClassName.get(packageName(commandType) + ".application",
                commandType.getSimpleName() + "Service");
        var commandsField = FieldSpec.builder(ClassName.get(commandType), "commands", PRIVATE, Modifier.FINAL).build();
        var service = TypeSpec.classBuilder(serviceType)
                .addModifiers(PUBLIC)
                .addAnnotation(Component.class)
                .addAnnotation(Transactional.class)
                .addField(commandsField)
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(PUBLIC)
                        .addParameter(ClassName.get(commandType), "commands")
                        .addStatement("this.commands = commands")
                        .build());
        operations.forEach(operation -> service.addMethod(serviceMethod(operation)));
        new JavaFileWriter(context.processingEnvironment(), "application")
                .writeFile(packageName(commandType), serviceType.simpleName(), service.build());
    }

    private static MethodSpec serviceMethod(ExecutableElement sourceMethod) {
        var method = MethodSpec.methodBuilder(sourceMethod.getSimpleName().toString())
                .addModifiers(PUBLIC)
                .returns(TypeName.get(sourceMethod.getReturnType()))
                .addParameters(sourceMethod.getParameters().stream()
                        .map(parameter -> ParameterSpec.builder(
                                TypeName.get(parameter.asType()), parameter.getSimpleName().toString()).build())
                        .toList())
                .addExceptions(sourceMethod.getThrownTypes().stream().map(TypeName::get).toList());
        var args = sourceMethod.getParameters().stream()
                .map(parameter -> parameter.getSimpleName().toString())
                .collect(java.util.stream.Collectors.joining(", "));
        if (sourceMethod.getReturnType().toString().equals("void")) {
            method.addStatement("commands.$N($L)", sourceMethod.getSimpleName(), args);
        } else {
            method.addStatement("return commands.$N($L)", sourceMethod.getSimpleName(), args);
        }
        return method.build();
    }

    private static String packageName(TypeElement type) {
        return type.getEnclosingElement() instanceof javax.lang.model.element.PackageElement packageElement
                ? packageElement.getQualifiedName().toString()
                : "";
    }

}
