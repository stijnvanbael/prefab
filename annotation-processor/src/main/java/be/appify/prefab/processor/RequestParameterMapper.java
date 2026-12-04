package be.appify.prefab.processor;

import be.appify.prefab.core.api.PrefabInternal;
import be.appify.prefab.processor.frontend.FrontendPlugin;
import com.palantir.javapoet.CodeBlock;
import java.util.List;

/**
 * Mapper class for converting request parameters using plugins and default rules.
 */
@PrefabInternal
public class RequestParameterMapper {
    private final List<PrefabPlugin> plugins;

    /**
     * Constructs a RequestParameterMapper with the given plugins.
     *
     * @param plugins the list of Prefab plugins
     */
    public RequestParameterMapper(List<PrefabPlugin> plugins) {
        this.plugins = plugins;
    }

    /**
     * Maps a shared request parameter for the given variable manifest, without frontend plugin contributions.
     *
     * @param parameter the variable manifest
     * @return a CodeBlock representing the mapped request parameter
     */
    public CodeBlock mapRequestParameter(VariableManifest parameter) {
        return plugins.stream()
                .filter(plugin -> !(plugin instanceof FrontendPlugin))
                .flatMap(plugin -> plugin.mapRequestParameter(parameter).stream())
                .findFirst()
                .orElseGet(() -> defaultMapping(parameter));
    }

    private CodeBlock defaultMapping(VariableManifest parameter) {
        if (parameter.type().isSingleValueType()) {
            return CodeBlock.of("request.$N() != null ? new $T(request.$N()) : null",
                    parameter.name(), parameter.type().asTypeName(), parameter.name());
        }
        return CodeBlock.of("request.$N()", parameter.name());
    }
}
