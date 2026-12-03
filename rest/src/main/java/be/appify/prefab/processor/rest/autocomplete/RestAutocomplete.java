package be.appify.prefab.processor.rest.autocomplete;

import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import com.palantir.javapoet.TypeSpec;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import javax.lang.model.element.Element;

import static be.appify.prefab.processor.CaseUtil.toKebabCase;

/** REST contributions for selected aggregate autocomplete operations. */
public final class RestAutocomplete {
    /**
     * Resolves the route consistently for generation and endpoint discovery.
     *
     * @param source the annotated field
     * @param field the field name
     * @return the effective REST method and path
     */
    public static RestEndpointSettings.Settings endpoint(Element source, String field) {
        var route = RestEndpointSettings.resolve(source, Autocomplete.class, "GET",
                "/" + toKebabCase(field) + "/autocomplete");
        var path = route.path().startsWith("/") ? route.path() : "/" + route.path();
        return new RestEndpointSettings.Settings(route.method(), path);
    }

    /** Adds the controller methods for the selected fields. */
    public void writeController(AggregateManifest manifest, List<Operation> exposed, TypeSpec.Builder builder) {
        var fields = selectedFields(exposed);
        new AutocompleteControllerWriter().autocompleteMethods(manifest, fields::contains).forEach(builder::addMethod);
    }

    /** Adds controller methods directly from the frontend-neutral operation model. */
    public void writeController(AggregateOperations aggregate, List<Operation> exposed, TypeSpec.Builder builder) {
        new AutocompleteControllerWriter().autocompleteMethods(aggregate, exposed).forEach(builder::addMethod);
    }

    /** Adds the test-client methods for the selected fields. */
    public void writeClient(AggregateManifest manifest, List<Operation> exposed, TypeSpec.Builder builder) {
        var fields = selectedFields(exposed);
        new AutocompleteTestClientWriter().autocompleteMethods(manifest, fields::contains).forEach(builder::addMethod);
    }

    /** Adds test-client methods directly from the frontend-neutral operation model. */
    public void writeClient(AggregateOperations aggregate, List<Operation> exposed, TypeSpec.Builder builder) {
        new AutocompleteTestClientWriter().autocompleteMethods(aggregate, exposed).forEach(builder::addMethod);
    }

    private static Set<String> selectedFields(List<Operation> exposed) {
        return exposed.stream().filter(Operation.Autocomplete.class::isInstance)
                .map(Operation.Autocomplete.class::cast)
                .map(Operation.Autocomplete::field)
                .collect(Collectors.toUnmodifiableSet());
    }
}
