package be.appify.prefab.processor.rest.getlist;

import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.ClassManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.error.NameSuggestions;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import com.palantir.javapoet.TypeSpec;
import java.util.stream.Stream;

/** REST contributions for a selected aggregate list operation. */
public final class RestGetList {
    private final PrefabContext context;
    private final GetListControllerWriter controller = new GetListControllerWriter();
    private final GetListTestClientWriter client = new GetListTestClientWriter();

    /** Creates the REST list contributor. */
    public RestGetList(PrefabContext context) {
        this.context = context;
    }

    /** Adds the controller method from the frontend-neutral aggregate and operation descriptors. */
    public void writeController(AggregateOperations aggregate, Operation.GetList operation, TypeSpec.Builder builder) {
        if (aggregate.isPolymorphic() || defaultSortIsValid(aggregate, operation)) {
            builder.addMethod(controller.getListMethod(aggregate, operation));
        }
    }

    /** Adds the controller method for a regular aggregate. */
    public void writeController(AggregateManifest manifest, TypeSpec.Builder builder) {
        var getList = manifest.annotationsOfType(GetList.class).stream().findFirst().orElseThrow();
        if (defaultSortIsValid(manifest, getList)) {
            builder.addMethod(controller.getListMethod(manifest, getList));
        }
    }

    /** Adds the controller method for a polymorphic aggregate. */
    public void writeController(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
        var getList = manifest.annotationsOfType(GetList.class).stream().findFirst().orElseThrow();
        builder.addMethod(controller.getListMethod(manifest, getList));
    }

    /** Adds the test-client method for a regular aggregate. */
    public void writeClient(AggregateManifest manifest, TypeSpec.Builder builder) {
        builder.addMethod(client.getListMethod(manifest));
    }

    /** Adds the test-client method from the frontend-neutral aggregate and operation descriptors. */
    public void writeClient(AggregateOperations aggregate, Operation.GetList operation, TypeSpec.Builder builder) {
        builder.addMethod(client.getListMethod(aggregate, operation));
    }

    /** Adds the test-client method for a polymorphic aggregate. */
    public void writeClient(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
        builder.addMethod(client.getListMethodForPolymorphic(manifest));
    }

    private boolean defaultSortIsValid(ClassManifest manifest, GetList getList) {
        var fieldNames = manifest.fields().stream().map(VariableManifest::name).toList();
        var unknown = Stream.of(getList.sorted())
                .map(SortOrder::property)
                .filter(field -> !fieldNames.contains(field))
                .toList();
        unknown.forEach(field -> context.logError(
                NameSuggestions.withHint(
                        "[@GetList] sorted: unknown property '%s' on %s.".formatted(field, manifest.simpleName()),
                        field, fieldNames),
                manifest.element()));
        return unknown.isEmpty();
    }

    private boolean defaultSortIsValid(AggregateOperations aggregate, Operation.GetList operation) {
        var fieldNames = aggregate.shape().fields().stream().map(field -> field.name()).toList();
        var unknown = operation.defaultSort().stream()
                .map(sort -> sort.property())
                .filter(field -> !fieldNames.contains(field))
                .toList();
        unknown.forEach(field -> context.logError(
                NameSuggestions.withHint(
                        "[@GetList] sorted: unknown property '%s' on %s.".formatted(field, aggregate.simpleName()),
                        field, fieldNames),
                operation.source()));
        return unknown.isEmpty();
    }
}
