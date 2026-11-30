package be.appify.prefab.processor.rest;

import be.appify.prefab.core.annotations.rest.Security;
import be.appify.prefab.core.binary.BinaryControllerUtil;
import be.appify.prefab.processor.BuilderWriter;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.RequestParameterBuilder;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.operation.AggregateOperations;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.lang.model.element.Modifier;

import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.multipart.MultipartFile;

import static be.appify.prefab.processor.CaseUtil.toKebabCase;
import static org.apache.commons.text.WordUtils.capitalize;
import static org.apache.commons.text.WordUtils.uncapitalize;
import static org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE;

/** Utility class for controller-related operations. */
public class ControllerUtil {

    private static final ClassName PRE_AUTHORIZE = ClassName.get("org.springframework.security.access.prepost", "PreAuthorize");
    private static final ClassName TAG = ClassName.get("io.swagger.v3.oas.annotations.tags", "Tag");
    private static final ClassName OPERATION = ClassName.get("io.swagger.v3.oas.annotations", "Operation");
    private static final ClassName PARAMETER = ClassName.get("io.swagger.v3.oas.annotations", "Parameter");
    private static final ClassName PARAMETER_IN = ClassName.get("io.swagger.v3.oas.annotations.enums", "ParameterIn");
    /** Name of the generated service method that checks whether an aggregate belongs to a parent. */
    public static final String BELONGS_TO_PARENT = "belongsToParent";
    /** Flag to indicate if Spring Security is included in the classpath. */
    public static final boolean SECURITY_INCLUDED = isSecurityIncluded();
    /** Flag to indicate if OpenAPI annotations (io.swagger.v3.oas.annotations) are on the classpath. */
    public static final boolean OPENAPI_INCLUDED = isOpenApiIncluded();

    private static boolean isSecurityIncluded() {
        try {
            Class.forName("org.springframework.security.access.prepost.PreAuthorize");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private static boolean isOpenApiIncluded() {
        try {
            Class.forName("io.swagger.v3.oas.annotations.Operation");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private ControllerUtil() {
    }

    /**
     * Generates the path for a given ClassManifest, considering its parent if present.
     *
     * @param manifest
     *         the ClassManifest for which to generate the path
     * @return the generated path as a String
     */
    public static String pathOf(ClassManifest manifest) {
        var parentPath = manifest.parent().map(ControllerUtil::parentPathSegment).orElse("");
        return parentPath + toKebabCase(manifest.plural());
    }

    /**
     * Generates the path for a given PolymorphicAggregateManifest, considering its parent if present.
     *
     * @param manifest
     *         the PolymorphicAggregateManifest for which to generate the path
     * @return the generated path as a String
     */
    public static String pathOf(PolymorphicAggregateManifest manifest) {
        var parentPath = manifest.parent().map(ControllerUtil::parentPathSegment).orElse("");
        return parentPath + toKebabCase(manifest.plural());
    }

    /**
     * Generates the path for the operations of an aggregate, considering its parent if present.
     *
     * @param aggregate
     *         the operations of the aggregate
     * @return the generated path as a String, without leading slash
     */
    public static String pathOf(AggregateOperations aggregate) {
        var parentPath = aggregate.parent()
                .map(parent -> "%s/{%s}/".formatted(toKebabCase(parent.plural()), parent.pathVariable()))
                .orElse("");
        return parentPath + toKebabCase(aggregate.plural());
    }

    private static String parentPathSegment(VariableManifest parent) {
        return "%s/{%s}/".formatted(
                toKebabCase(parent.type().parameters().getFirst().plural()),
                parentPathVariable(parent));
    }

    /**
     * Name of the path variable that holds the id of the parent aggregate. A parent field that is already called
     * {@code projectId} keeps that name instead of becoming {@code projectIdId}.
     *
     * @param parent
     *         the field annotated with {@code @Parent}
     * @return the path variable name
     */
    public static String parentPathVariable(VariableManifest parent) {
        var name = uncapitalize(parent.name());
        return name.length() > 2 && name.endsWith("Id") ? name : name + "Id";
    }

    /**
     * Builds the expression for the start of the {@code Location} header of a created child aggregate, such as
     * {@code "/projects/" + projectId + "/tasks/"}; without a parent it is the plain collection path.
     *
     * @param parent
     *         the parent field of the created aggregate, if any
     * @param plural
     *         the plural name of the created aggregate
     * @return the code block that evaluates to the path prefix
     */
    public static CodeBlock locationPrefix(Optional<VariableManifest> parent, String plural) {
        var ownPath = "/" + toKebabCase(plural) + "/";
        return parent.filter(p -> !p.type().parameters().isEmpty())
                .map(p -> CodeBlock.of("$S + $N + $S",
                        "/" + toKebabCase(p.type().parameters().getFirst().plural()) + "/",
                        parentPathVariable(p),
                        ownPath))
                .orElseGet(() -> CodeBlock.of("$S", ownPath));
    }

    /**
     * Makes an endpoint on a child aggregate only reachable through the parent it belongs to: adds the parent path
     * variable and answers 404 when the aggregate with the given {@code id} belongs to another parent.
     *
     * @param method
     *         the endpoint method, which already has an {@code id} parameter and returns a {@code ResponseEntity}
     * @param parent
     *         the parent field of the aggregate, if any
     */
    public static void guardParent(MethodSpec.Builder method, Optional<VariableManifest> parent) {
        parent.ifPresent(p -> {
            var variable = parentPathVariable(p);
            var parameter = ParameterSpec.builder(String.class, variable).addAnnotation(PathVariable.class);
            pathParameterAnnotation("The " + parentTypeName(p) + " ID").ifPresent(parameter::addAnnotation);
            method.addParameter(parameter.build());
            method.beginControlFlow("if (!service.$N($N, id))", BELONGS_TO_PARENT, variable)
                    .addStatement("return $T.notFound().build()", ResponseEntity.class)
                    .endControlFlow();
        });
    }

    private static String parentTypeName(VariableManifest parent) {
        return parent.type().parameters().isEmpty()
                ? parent.type().simpleName()
                : parent.type().parameters().getFirst().simpleName();
    }

    /**
     * Converts a Sort object into an array of request parameters.
     *
     * @param sort
     *         the Sort object to convert
     * @return an array of request parameters representing the sort order
     */
    public static String[] toRequestParams(Sort sort) {
        var params = new ArrayList<String>();
        sort.forEach(order -> params.add(order.getProperty() + "," + order.getDirection().name()));
        return params.toArray(new String[0]);
    }

    /**
     * Generates an Optional AnnotationSpec for security based on the provided Security annotation.
     *
     * @param security
     *         the Security annotation to evaluate
     * @return an Optional containing the AnnotationSpec if security is enabled, otherwise an empty Optional
     */
    public static Optional<AnnotationSpec> securedAnnotation(Security security) {
        if (!SECURITY_INCLUDED) {
            return Optional.empty();
        }
        if (!security.enabled()) {
            return Optional.of(AnnotationSpec.builder(PRE_AUTHORIZE)
                    .addMember("value", "$S", "permitAll()")
                    .build());
        }
        if (hasAuthority(security)) {
            return Optional.of(AnnotationSpec.builder(PRE_AUTHORIZE)
                    .addMember("value", "$S", "hasAuthority('%s')" .formatted(security.authority()))
                    .build());
        }
        return hasRole(security) ?
                Optional.of(AnnotationSpec.builder(PRE_AUTHORIZE)
                        .addMember("value", "$S", "hasRole('%s')" .formatted(security.role()))
                        .build()) :
                Optional.of(AnnotationSpec.builder(PRE_AUTHORIZE)
                        .addMember("value", "$S", "isAuthenticated()")
                        .build());
    }

    /**
     * Generates a CodeBlock for mocking a user in tests based on the provided Security annotation.
     *
     * @param security
     *         the Security annotation to evaluate
     * @return a CodeBlock for mocking a user if security is enabled, otherwise an empty CodeBlock
     */
    public static CodeBlock withMockUser(Security security) {
        if (!SECURITY_INCLUDED) {
            return CodeBlock.of("");
        }
        return security.enabled() ?
                CodeBlock.of("\n.with(applySecurityOverride($T.user(\"test\")$L))",
                        ClassName.get("org.springframework.security.test.web.servlet.request", "SecurityMockMvcRequestPostProcessors"),
                        withSecurity(security))
                : CodeBlock.of("");
    }

    private static CodeBlock withSecurity(Security security) {
        if (hasAuthority(security)) {
            return CodeBlock.of(".authorities(new $T($S))",
                        ClassName.get("org.springframework.security.core.authority", "SimpleGrantedAuthority"),
                        security.authority());
        }
        return hasRole(security)
                ? CodeBlock.of(".roles($S)", security.role())
                : CodeBlock.of("");
    }

    private static boolean hasAuthority(Security security) {
        return !security.authority().isBlank();
    }

    private static boolean hasRole(Security security) {
        return security.authority().isBlank() && !security.role().isBlank();
    }

    /**
     * Generates an AnnotationSpec for OpenAPI @Tag to group controller endpoints.
     * Returns empty if OpenAPI annotations are not on the classpath.
     *
     * @param name
     *         the tag name (usually the domain class name)
     * @return an Optional containing the AnnotationSpec if OpenAPI is available
     */
    public static Optional<AnnotationSpec> tagAnnotation(String name) {
        if (!OPENAPI_INCLUDED) {
            return Optional.empty();
        }
        return Optional.of(AnnotationSpec.builder(TAG)
                .addMember("name", "$S", name)
                .build());
    }

    /**
     * Generates an AnnotationSpec for OpenAPI @Operation describing an endpoint.
     * Returns empty if OpenAPI annotations are not on the classpath.
     *
     * @param summary
     *         a short summary of the operation
     * @return an Optional containing the AnnotationSpec if OpenAPI is available
     */
    public static Optional<AnnotationSpec> operationAnnotation(String summary) {
        if (!OPENAPI_INCLUDED) {
            return Optional.empty();
        }
        return Optional.of(AnnotationSpec.builder(OPERATION)
                .addMember("summary", "$S", summary)
                .build());
    }

    /**
     * Generates an AnnotationSpec for OpenAPI @Parameter describing a path variable.
     * Returns empty if OpenAPI annotations are not on the classpath.
     *
     * @param description
     *         a description of the parameter
     * @return an Optional containing the AnnotationSpec if OpenAPI is available
     */
    public static Optional<AnnotationSpec> pathParameterAnnotation(String description) {
        if (!OPENAPI_INCLUDED) {
            return Optional.empty();
        }
        return Optional.of(AnnotationSpec.builder(PARAMETER)
                .addMember("description", "$S", description)
                .addMember("in", "$T.PATH", PARAMETER_IN)
                .build());
    }

    /**
     * Generates an AnnotationSpec for RequestMapping with optional multipart form data consumption.
     *
     * @param method
     *         the HTTP method for the request mapping
     * @param path
     *         the path for the request mapping
     * @param requestParts
     *         the list of request parts to determine if multipart form data is needed
     * @return the generated AnnotationSpec for RequestMapping
     */
    public static AnnotationSpec requestMapping(String method, String path, List<ParameterSpec> requestParts) {
        var requestMapping = AnnotationSpec.builder(RequestMapping.class)
                .addMember("method", "$T.$N", RequestMethod.class, method)
                .addMember("path", "$S", path);
        if (!requestParts.isEmpty()) {
            requestMapping.addMember("consumes", "$S", MULTIPART_FORM_DATA_VALUE);
        }
        return requestMapping.build();
    }

    /**
     * Generates an AnnotationSpec for RequestMapping.
     *
     * @param method
     *         the HTTP method for the request mapping
     * @param path
     *         the path for the request mapping
     * @return the generated AnnotationSpec for RequestMapping
     */
    public static AnnotationSpec requestMapping(String method, String path) {
        return AnnotationSpec.builder(RequestMapping.class)
                .addMember("method", "$T.$N", RequestMethod.class, method)
                .addMember("path", "$S", path)
                .build();
    }

    /**
     * Generates the response type ClassName for a given ClassManifest.
     *
     * @param manifest
     *         the ClassManifest for which to generate the response type
     * @return the generated response type as a ClassName
     */
    public static ClassName responseType(ClassManifest manifest) {
        return ClassName.get("%s.infrastructure.http" .formatted(manifest.packageName()),
                "%sResponse" .formatted(manifest.simpleName()));
    }

    /**
     * Generates the response type ClassName for a given PolymorphicAggregateManifest.
     *
     * @param manifest
     *         the PolymorphicAggregateManifest for which to generate the response type
     * @return the generated response type as a ClassName
     */
    public static ClassName responseType(PolymorphicAggregateManifest manifest) {
        return ClassName.get("%s.infrastructure.http" .formatted(manifest.packageName()),
                "%sResponse" .formatted(manifest.simpleName()));
    }

    /**
     * Writes a record TypeSpec based on the provided class name, fields, and parameter builder.
     *
     * @param name
     *         the ClassName for the record
     * @param fields
     *         the list of VariableManifest fields for the record
     * @param parameterBuilder
     *         the RequestParameterBuilder to build parameters
     * @param builderSetterPrefix
     *         the prefix used for builder setter methods (e.g. {@code "with"}); use {@code ""} for prefix-less names
     * @return the generated TypeSpec for the record
     */
    public static TypeSpec writeRecord(
            ClassName name,
            List<VariableManifest> fields,
            RequestParameterBuilder parameterBuilder,
            String builderSetterPrefix
    ) {
        var constructorParams = fields.stream()
                .flatMap(param -> parameterBuilder.buildBodyParameter(param)
                        .or(() -> parameterBuilder.buildMethodParameter(param))
                        .stream())
                .toList();
        var type = TypeSpec.recordBuilder(name)
                .addModifiers(Modifier.PUBLIC)
                .recordConstructor(MethodSpec.compactConstructorBuilder()
                        .addParameters(constructorParams)
                        .build());
        type.addMethods(fields.stream()
                .filter(field -> parameterBuilder.buildMethodParameter(field).isPresent())
                .flatMap(field -> parameterBuilder.buildBodyParameter(field).stream())
                .map(parameter -> ParameterSpec.builder(parameter.type(), parameter.name()).build())
                .map(parameter -> withMethod(name, parameter, constructorParams, fields, builderSetterPrefix))
                .toList());
        new BuilderWriter(builderSetterPrefix).enrichWithBuilder(type, name, constructorParams);
        return type.build();
    }

    private static MethodSpec withMethod(TypeName type, ParameterSpec parameter, List<ParameterSpec> components,
            List<VariableManifest> fields, String setterPrefix) {
        var setter = setterPrefix.isEmpty() ? parameter.name() : setterPrefix + capitalize(parameter.name());
        var method = MethodSpec.methodBuilder("with%s" .formatted(capitalize(parameter.name())))
                .addModifiers(Modifier.PUBLIC)
                .returns(type)
                .addParameter(parameter);
        if (components.stream().anyMatch(component ->
                component.name().equals(parameter.name()) && component.type().equals(parameter.type()))) {
            method.addStatement("return toBuilder().$N($N).build()", setter, parameter.name());
        } else {
            method.addStatement("return new $T($L)", type, fields.stream()
                    .map(VariableManifest::name)
                    .collect(java.util.stream.Collectors.joining(", ")));
        }
        return method.build();
    }

    /**
     * Writes the chain of {@code with} calls that hands the request parts of a multipart request to the request
     * record. A multipart file is adapted to the transport-neutral upload the record holds.
     *
     * @param requestParts
     *         the controller parameters that carry the request parts
     * @param separator
     *         the text between the calls
     * @return the code of the calls
     */
    public static CodeBlock withCalls(List<ParameterSpec> requestParts, String separator) {
        return requestParts.stream()
                .map(part -> part.type().equals(ClassName.get(MultipartFile.class))
                        ? CodeBlock.of(".with$L($T.toUpload($N))", capitalize(part.name()),
                                BinaryControllerUtil.class, part.name())
                        : CodeBlock.of(".with$L($N)", capitalize(part.name()), part.name()))
                .collect(CodeBlock.joining(separator));
    }
}
