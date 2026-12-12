package be.appify.prefab.processor;

import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.processor.observation.ObservationCodeWriter;
import be.appify.prefab.processor.operation.AggregateOperations;
import io.micrometer.observation.ObservationRegistry;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.element.Modifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import static org.apache.commons.text.WordUtils.uncapitalize;

class ApplicationWriter {
    private static final ClassName TRANSACTIONAL = ClassName.get("org.springframework.transaction.annotation", "Transactional");
    private final FileOutput fileWriter;
    private final PrefabContext context;

    ApplicationWriter(PrefabContext context) {
        this.context = context;
        fileWriter = new OutputTargetFileOutput(context, "application", OutputTarget.MAIN);
    }

    void writeApplicationLayer(AggregateManifest manifest) {
        fileWriter.setOriginatingElements(manifest.type().asElement());
        writeService(manifest);
    }

    void writePolymorphicApplicationLayer(PolymorphicAggregateManifest manifest) {
        fileWriter.setOriginatingElements(manifest.type().asElement());
        writePolymorphicService(manifest);
    }

    private void writeService(AggregateManifest manifest) {
        var serviceName = "%sService".formatted(manifest.simpleName());
        var type = TypeSpec.classBuilder(serviceName)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(ClassName.get(Component.class))
                .addAnnotation(TRANSACTIONAL);
        type.addField(loggerField(manifest.packageName() + ".application", serviceName));
        var dependencies = new LinkedHashSet<>(collectDependencies(manifest));
        if (context.configuration().observationsEnabled()) {
            dependencies.add(ClassName.get(ObservationRegistry.class));
        }
        dependencies.forEach(dependency -> type.addField(FieldSpec.builder(
                        dependency,
                        nameOf(dependency))
                .addModifiers(Modifier.PRIVATE, Modifier.FINAL)
                .build()));
        var constructor = MethodSpec.constructorBuilder()
                .addModifiers(Modifier.PUBLIC)
                .addParameters(dependencies.stream().map(dependency ->
                                ParameterSpec.builder(dependency, nameOf(dependency))
                                        .build())
                        .toList());
        dependencies.forEach(
                dependency -> constructor.addStatement("this.$N = $N", nameOf(dependency), nameOf(dependency)));
        type.addMethod(constructor.build());
        manifest.parent().ifPresent(parent -> type.addMethod(
                ObservationCodeWriter.serviceMethod(context,
                        belongsToParentMethod(parent, uncapitalize(manifest.simpleName()) + "Repository"),
                        manifest.simpleName())));
        new PluginContributions(context)
                .apply(manifest.type().asElement(), type, OutputTarget.TEST, plugin -> plugin.writeService(manifest, type));
        if (manifest.parent().isPresent()) {
            new ParentScopedServiceMethods().addTo(type, AggregateOperations.of(manifest));
        }
        fileWriter.writeFile(manifest.packageName(), serviceName, type.build());
    }

    private void writePolymorphicService(PolymorphicAggregateManifest manifest) {
        var serviceName = "%sService".formatted(manifest.simpleName());
        var repositoryType = ClassName.get("%s.application".formatted(manifest.packageName()),
                "%sRepository".formatted(manifest.simpleName()));
        var repositoryName = uncapitalize(manifest.simpleName()) + "Repository";
        var type = TypeSpec.classBuilder(serviceName)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(ClassName.get(Component.class))
                .addAnnotation(TRANSACTIONAL);
        type.addField(loggerField(manifest.packageName() + ".application", serviceName));
        type.addField(FieldSpec.builder(repositoryType, repositoryName, Modifier.PRIVATE, Modifier.FINAL).build());

        var extraDependencies = new LinkedHashSet<>(collectPolymorphicExtraDependencies(manifest));
        if (context.configuration().observationsEnabled()) {
            extraDependencies.add(ClassName.get(ObservationRegistry.class));
        }
        extraDependencies.forEach(dep -> type.addField(FieldSpec.builder(dep, nameOf(dep), Modifier.PRIVATE, Modifier.FINAL).build()));

        var constructor = MethodSpec.constructorBuilder()
                .addModifiers(Modifier.PUBLIC)
                .addParameter(repositoryType, repositoryName);
        extraDependencies.forEach(dep -> constructor.addParameter(dep, nameOf(dep)));
        constructor.addStatement("this.$N = $N", repositoryName, repositoryName);
        extraDependencies.forEach(dep -> constructor.addStatement("this.$N = $N", nameOf(dep), nameOf(dep)));
        type.addMethod(constructor.build());
        manifest.parent().ifPresent(parent -> type.addMethod(
                ObservationCodeWriter.serviceMethod(context, belongsToParentMethod(parent, repositoryName),
                        manifest.simpleName())));

        new PluginContributions(context)
                .apply(manifest.type().asElement(), type, OutputTarget.TEST, plugin -> plugin.writePolymorphicService(manifest, type));
        if (manifest.parent().isPresent()) {
            new ParentScopedServiceMethods().addTo(type, AggregateOperations.of(manifest));
        }
        fileWriter.writeFile(manifest.packageName(), serviceName, type.build());
    }

    /**
     * Lets callers check that a child aggregate belongs to a parent. Kept for existing callers; the parent-scoped
     * overloads of the operations apply the check themselves.
     */
    private static MethodSpec belongsToParentMethod(VariableManifest parent, String repositoryName) {
        return MethodSpec.methodBuilder(ParentBindings.BELONGS_TO_PARENT)
                .addModifiers(Modifier.PUBLIC)
                .returns(boolean.class)
                .addParameter(String.class, "parentId")
                .addParameter(String.class, "id")
                .addStatement("return $N.findById(id).map(aggregate -> parentId.equals(aggregate.$N().id()))"
                        + ".orElse(false)", repositoryName, parent.name())
                .build();
    }

    private Set<TypeName> collectPolymorphicExtraDependencies(PolymorphicAggregateManifest manifest) {
        var aggregateType = manifest.type().asElement();
        return context.plugins().stream()
                .filter(plugin -> context.isPluginEnabledFor(aggregateType, plugin.getClass()))
                .filter(plugin -> context.getOutputTargetFor(aggregateType, plugin.getClass()) != OutputTarget.TEST)
                .flatMap(plugin -> context.callPlugin(plugin, aggregateType,
                        () -> plugin.getPolymorphicServiceDependencies(manifest)).stream())
                .collect(Collectors.toSet());
    }

    private static FieldSpec loggerField(String packageName, String className) {
        return FieldSpec.builder(Logger.class, "log", Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .initializer("$T.getLogger($T.class)", ClassName.get(LoggerFactory.class),
                        ClassName.get(packageName, className))
                .build();
    }

    private String nameOf(TypeName type) {
        return type instanceof ClassName className
                ? uncapitalize(className.simpleName())
                : uncapitalize(type.toString().substring(type.toString().lastIndexOf('.') + 1));
    }

    private Set<TypeName> collectDependencies(AggregateManifest manifest) {
        var aggregateType = manifest.type().asElement();
        return Stream.concat(context.plugins().stream()
                                .filter(plugin -> context.isPluginEnabledFor(aggregateType, plugin.getClass()))
                                .filter(plugin -> context.getOutputTargetFor(aggregateType, plugin.getClass()) != OutputTarget.TEST)
                                .flatMap(plugin -> context.callPlugin(plugin, aggregateType,
                                        () -> plugin.getServiceDependencies(manifest)).stream()),
                        Stream.of(ClassName.get("%s.application".formatted(manifest.type().packageName()),
                                "%sRepository".formatted(manifest.type().simpleName()))))
                .collect(Collectors.toSet());
    }

}
