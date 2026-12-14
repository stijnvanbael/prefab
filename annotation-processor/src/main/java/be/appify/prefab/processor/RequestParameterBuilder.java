package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Text;
import be.appify.prefab.core.annotations.operation.ServiceKey;
import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.core.api.PrefabInternal;
import be.appify.prefab.processor.dbmigration.DataType;
import be.appify.prefab.processor.frontend.FrontendPlugin;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ParameterSpec;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import java.util.ArrayList;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Builder class for creating request parameters using plugins and default rules.
 */
@PrefabApi
public class RequestParameterBuilder {
    private final List<PrefabPlugin> plugins;

    /**
     * Constructs a RequestParameterBuilder with the given plugins.
     *
     * @param plugins the list of Prefab plugins
     */
    @PrefabInternal
    public RequestParameterBuilder(List<PrefabPlugin> plugins) {
        this.plugins = plugins;
    }

    /**
     * Constructs a builder for the active processing environment.
     *
     * @param plugins the list of Prefab plugins
     * @param processingEnvironment the active processing environment
     */
    @PrefabInternal
    public RequestParameterBuilder(List<PrefabPlugin> plugins, ProcessingEnvironment processingEnvironment) {
        this(plugins);
    }

    /**
     * Builds a shared body parameter for the given variable manifest. Frontend plugins do not alter shared bodies.
     *
     * @param parameter the variable manifest
     * @return an optional ParameterSpec representing the body parameter
     */
    public Optional<ParameterSpec> buildBodyParameter(VariableManifest parameter) {
        return sharedPlugins().flatMap(plugin -> plugin.requestBodyParameter(parameter).stream())
                .findFirst()
                .or(() -> defaultParameters(parameter));
    }

    /**
     * Builds a method parameter for the given variable manifest using all plugins.
     * Frontends should use the overload that selects their own frontend instead.
     *
     * @param parameter the variable manifest
     * @return an optional ParameterSpec representing the method parameter
     */
    public Optional<ParameterSpec> buildMethodParameter(VariableManifest parameter) {
        return plugins.stream().flatMap(plugin -> plugin.requestMethodParameter(parameter).stream())
                .findFirst();
    }

    /**
     * Builds a shared method parameter without consulting frontend-specific transport hooks.
     *
     * @param parameter the variable manifest
     * @return an optional shared parameter
     */
    public Optional<ParameterSpec> buildSharedMethodParameter(VariableManifest parameter) {
        return sharedPlugins()
                .flatMap(plugin -> plugin.requestMethodParameter(parameter).stream())
                .findFirst();
    }

    /**
     * Builds a transport method parameter using shared plugins and the selected frontend only.
     *
     * @param parameter the variable manifest
     * @param frontendId the frontend identifier
     * @return an optional transport parameter
     */
    public Optional<ParameterSpec> buildMethodParameter(VariableManifest parameter, String frontendId) {
        return plugins.stream()
                .filter(plugin -> !(plugin instanceof FrontendPlugin frontend) || frontend.id().equals(frontendId))
                .flatMap(plugin -> plugin.requestMethodParameter(parameter).stream())
                .findFirst();
    }

    /**
     * Builds a plain parameter for use in test client methods, without validation or documentation annotations.
     *
     * @param parameter the variable manifest
     * @return an optional ParameterSpec with no annotations
     */
    public Optional<ParameterSpec> buildTestClientParameter(VariableManifest parameter) {
        // A REST test client sends what the controller receives, so a method parameter wins over the body type
        return buildMethodParameter(parameter)
                .or(() -> plugins.stream().flatMap(plugin -> plugin.requestBodyParameter(parameter).stream())
                        .findFirst())
                .map(spec -> ParameterSpec.builder(spec.type(), spec.name()).build())
                .or(() -> plainParameter(parameter));
    }

    /**
     * Builds a test-client parameter for one frontend without consulting other frontends.
     *
     * @param parameter the variable manifest
     * @param frontendId the frontend identifier
     * @return an optional unannotated transport parameter
     */
    public Optional<ParameterSpec> buildTestClientParameter(VariableManifest parameter, String frontendId) {
        return buildMethodParameter(parameter, frontendId)
                .or(() -> sharedPlugins().flatMap(plugin -> plugin.requestBodyParameter(parameter).stream())
                        .findFirst())
                .map(spec -> ParameterSpec.builder(spec.type(), spec.name()).build())
                .or(() -> plainParameter(parameter));
    }

    private Stream<PrefabPlugin> sharedPlugins() {
        return plugins.stream().filter(plugin -> !(plugin instanceof FrontendPlugin));
    }

    private static Optional<ParameterSpec> plainParameter(VariableManifest parameter) {
        var effectiveType = parameter.type().isSingleValueType()
                ? parameter.type().fields().getFirst().type().asBoxed()
                : parameter.type();
        return Optional.of(ParameterSpec.builder(effectiveType.asTypeName(), parameter.name()).build());
    }

    /**
     * {@code @Text} cannot be placed on parameters, so a parameter inherits it from the field of the same name
     * in the declaring type; such a column is unbounded and must not get the default length limit.
     */
    private static boolean initialisesTextField(VariableManifest parameter) {
        return parameter.element().getEnclosingElement() instanceof ExecutableElement executable
                && executable.getEnclosingElement() instanceof TypeElement type
                && type.getEnclosedElements().stream()
                .filter(e -> e.getKind() == ElementKind.FIELD || e.getKind() == ElementKind.RECORD_COMPONENT)
                .filter(e -> e.getSimpleName().contentEquals(parameter.name()))
                .anyMatch(e -> e.getAnnotation(Text.class) != null);
    }

    /**
     * Rejects {@code BigDecimal} and {@code BigInteger} values that do not fit the column declared for the field, so
     * that the database never has to round or overflow them. The limits come from {@code @Decimal} or, without it,
     * from the default column precision.
     */
    private static Optional<AnnotationSpec> digitsConstraint(
            VariableManifest parameter,
            TypeManifest effectiveType,
            List<? extends AnnotationManifest<?>> annotations
    ) {
        if (!effectiveType.is(BigDecimal.class) && !effectiveType.is(BigInteger.class)) {
            return Optional.empty();
        }
        var declared = parameter.type().isSingleValueType()
                ? Stream.concat(annotations.stream(),
                        parameter.type().fields().getFirst().annotations().stream()).toList()
                : annotations;
        if (declared.stream().anyMatch(annotation -> annotation.type().is(Digits.class))) {
            return Optional.empty();
        }
        if (!(DataType.typeOf(effectiveType, declared) instanceof DataType.Decimal decimal)) {
            return Optional.empty();
        }
        return Optional.of(AnnotationSpec.builder(Digits.class)
                .addMember("integer", "$L", decimal.precision() - decimal.scale())
                .addMember("fraction", "$L", decimal.scale())
                .build());
    }

    private Optional<ParameterSpec> defaultParameters(VariableManifest parameter) {
        var effectiveType = parameter.type().isSingleValueType()
                ? parameter.type().fields().getFirst().type().asBoxed()
                : parameter.type();
        var builder = ParameterSpec.builder(effectiveType.asTypeName(), parameter.name());
        var effectiveAnnotations = InheritedConstraints.effectiveAnnotations(parameter);
        var annotations = new ArrayList<>(effectiveAnnotations.stream()
                .filter(annotation -> !annotation.type().is(ServiceKey.class))
                .map(AnnotationManifest::asSpec).toList());
        var alreadyValidated = parameter.annotations().stream().anyMatch(a -> a.type().is(Valid.class));
        if (!effectiveType.isStandardType() && !effectiveType.isEnum() && !alreadyValidated) {
            annotations.add(AnnotationSpec.builder(Valid.class).build());
        } else if (effectiveType.is(String.class) && effectiveAnnotations.stream()
                .noneMatch(a -> a.type().is(Size.class)) && !initialisesTextField(parameter)) {
            annotations.add(AnnotationSpec.builder(Size.class).addMember("max", "255").build());
        }
        digitsConstraint(parameter, effectiveType, effectiveAnnotations).ifPresent(annotations::add);
        return Optional.of(builder.addAnnotations(annotations).build());
    }
}
