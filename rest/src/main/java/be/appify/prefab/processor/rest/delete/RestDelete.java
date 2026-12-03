package be.appify.prefab.processor.rest.delete;

import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import com.palantir.javapoet.TypeSpec;

/** REST contributions for a selected aggregate delete operation. */
public final class RestDelete {
    private final PrefabContext context;
    private final DeleteControllerWriter controller = new DeleteControllerWriter();
    private final DeleteTestClientWriter client = new DeleteTestClientWriter();

    /** Creates the REST delete contributor. */
    public RestDelete(PrefabContext context) {
        this.context = context;
    }

    /** Adds the controller method for a regular aggregate. */
    public void writeController(AggregateManifest manifest, Operation.Delete operation, TypeSpec.Builder builder) {
        var typeDelete = manifest.annotationsOfType(Delete.class).stream().findFirst();
        var method = manifest.methodsWith(Delete.class).stream().findFirst();
        if (typeDelete.isPresent() && method.isPresent()) {
            context.logError("[@Delete] " + method.get().getSimpleName()
                    + ": @Delete cannot be present on both the class and method.\n"
                    + "Suggested fix: place @Delete on either the class or the method, not both.", method.get());
            return;
        }
        builder.addMethod(controller.deleteMethod(manifest, operation.source().getAnnotation(Delete.class),
                operation.source()));
    }

    /** Adds the controller method from the frontend-neutral aggregate and operation descriptors. */
    public void writeController(AggregateOperations aggregate, Operation.Delete operation, TypeSpec.Builder builder) {
        var typeDelete = aggregate.source().getAnnotation(Delete.class);
        var method = aggregate.source().getEnclosedElements().stream()
                .filter(element -> element.getAnnotation(Delete.class) != null)
                .findFirst();
        if (typeDelete != null && method.isPresent()) {
            context.logError("[@Delete] " + method.get().getSimpleName()
                    + ": @Delete cannot be present on both the class and method.\n"
                    + "Suggested fix: place @Delete on either the class or the method, not both.", method.get());
            return;
        }
        builder.addMethod(controller.deleteMethod(aggregate, operation));
    }

    /** Adds the controller method for a polymorphic aggregate from the operation contract. */
    public void writePolymorphicController(
            AggregateOperations aggregate,
            Operation.Delete operation,
            TypeSpec.Builder builder
    ) {
        builder.addMethod(controller.deleteMethod(aggregate, operation));
    }

    /** Adds the controller method for a polymorphic aggregate. */
    public void writeController(PolymorphicAggregateManifest manifest, Operation.Delete operation,
            TypeSpec.Builder builder) {
        builder.addMethod(controller.deleteMethodForPolymorphic(manifest, operation.source().getAnnotation(Delete.class)));
    }

    /** Adds the test-client methods for a regular aggregate. */
    public void writeClient(AggregateManifest manifest, TypeSpec.Builder builder) {
        client.deleteMethods(manifest).forEach(builder::addMethod);
    }

    /** Adds test-client methods from the frontend-neutral aggregate and operation descriptors. */
    public void writeClient(AggregateOperations aggregate, Operation.Delete operation, TypeSpec.Builder builder) {
        client.deleteMethods(aggregate, operation).forEach(builder::addMethod);
    }

    /** Adds polymorphic test-client methods from the frontend-neutral descriptors. */
    public void writePolymorphicClient(
            AggregateOperations aggregate,
            Operation.Delete operation,
            TypeSpec.Builder builder
    ) {
        client.deleteMethods(aggregate, operation).forEach(builder::addMethod);
    }

    /** Adds the test-client methods for a polymorphic aggregate. */
    public void writeClient(PolymorphicAggregateManifest manifest, TypeSpec.Builder builder) {
        client.deleteMethodsForPolymorphic(manifest).forEach(builder::addMethod);
    }
}
