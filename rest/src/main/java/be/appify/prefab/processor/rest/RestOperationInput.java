package be.appify.prefab.processor.rest;

import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.processor.OutputTargetFileOutput;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.RequestRecordWriter;
import be.appify.prefab.processor.VariableManifest;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.lang.model.element.TypeElement;

/**
 * Describes how an HTTP request maps to an operation's frontend-neutral service inputs.
 */
public final class RestOperationInput {
    private final List<VariableManifest> parameters;
    private final Optional<String> parent;
    private final Set<String> keys;
    private final Set<String> paths;
    private final PrefabContext context;

    /**
     * Creates an HTTP binding for the operation parameters.
     *
     * @param parameters operation parameters in declaration order
     * @param parent parent parameter name, when supplied separately
     * @param keys explicitly declared service key names
     * @param paths REST route placeholder names
     * @param context processor context
     */
    public RestOperationInput(List<VariableManifest> parameters, Optional<String> parent, Set<String> keys,
            Set<String> paths, PrefabContext context) {
        this.parameters = List.copyOf(parameters);
        this.parent = parent;
        this.keys = Set.copyOf(keys);
        this.paths = Set.copyOf(paths);
        this.context = context;
    }

    /** Returns the values supplied in the HTTP body. */
    public List<VariableManifest> body() {
        return parameters.stream().filter(this::notParent).filter(p -> !paths.contains(p.name())).toList();
    }

    /** Returns the fields of the shared application request. */
    public List<VariableManifest> sharedBody() {
        return parameters.stream().filter(this::notParent).filter(p -> !keys.contains(p.name())).toList();
    }

    /** Returns whether the HTTP body differs from the shared request. */
    public boolean needsAdapter() {
        return !body().stream().map(VariableManifest::name).toList()
                .equals(sharedBody().stream().map(VariableManifest::name).toList());
    }

    /**
     * Writes an adapter body when it differs from the shared request.
     *
     * @param packageName aggregate package
     * @param name unique HTTP request type name
     * @param origin originating source type
     * @return the generated adapter type
     */
    public ClassName writeAdapter(String packageName, String name, TypeElement origin) {
        var type = ClassName.get(packageName + ".infrastructure.http", name);
        var output = new OutputTargetFileOutput(context, "infrastructure.http", OutputTarget.MAIN);
        output.setOriginatingElements(origin);
        output.writeFile(packageName, name,
                RequestRecordWriter.writeRecord(type, body(), context.requestParameterBuilder(),
                        context.builderSetterPrefix()));
        return type;
    }

    /**
     * Returns the expression supplying a service key from the path or HTTP body.
     *
     * @param name service key name
     * @return Java expression for the value
     */
    public CodeBlock keyValue(String name) {
        return keyValue(name, "request");
    }

    /** Returns the key expression using the specified HTTP body variable. */
    public CodeBlock keyValue(String name, String bodyVariable) {
        return paths.contains(name) ? CodeBlock.of("$N", name) : CodeBlock.of("$N.$N()", bodyVariable, name);
    }

    /**
     * Builds the shared request from path and body values.
     *
     * @param type shared request type
     * @return constructor expression
     */
    public CodeBlock sharedRequest(ClassName type) {
        return sharedRequest(type, "request");
    }

    /** Builds a shared request using the specified HTTP body variable. */
    public CodeBlock sharedRequest(ClassName type, String bodyVariable) {
        return sharedRequest(type, bodyVariable, Map.of());
    }

    /** Builds a shared request using explicit expressions for selected multipart fields. */
    public CodeBlock sharedRequest(ClassName type, String bodyVariable, Map<String, CodeBlock> overrides) {
        var values = sharedBody().stream().map(parameter -> {
            if (overrides.containsKey(parameter.name())) {
                return overrides.get(parameter.name());
            }
            if (paths.contains(parameter.name())) {
                return CodeBlock.of("$N", parameter.name());
            }
            var field = context.requestParameterBuilder().buildBodyParameter(parameter)
                    .or(() -> context.requestParameterBuilder().buildSharedMethodParameter(parameter))
                    .orElseThrow(() -> new IllegalStateException("No shared request field for " + parameter.name()));
            return CodeBlock.of("$N.$N()", bodyVariable, field.name());
        }).collect(CodeBlock.joining(", "));
        return CodeBlock.of("new $T($L)", type, values);
    }

    private boolean notParent(VariableManifest parameter) {
        return parent.map(name -> !name.equals(parameter.name())).orElse(true);
    }
}
