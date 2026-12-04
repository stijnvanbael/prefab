package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.rest.PathVariables;
import be.appify.prefab.processor.rest.RestEndpointSettings;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import javax.lang.model.element.ExecutableElement;

/** Resolves the explicitly declared shared create-or-update operation. */
public final class CreateOrUpdateBinding {
    private CreateOrUpdateBinding() {
    }

    /**
     * Finds the named update when the constructor declares one unambiguous binding.
     *
     * @param aggregate the aggregate
     * @param constructor the create constructor
     * @return the update method, if the declaration resolves
     */
    public static Optional<ExecutableElement> updateOf(AggregateManifest aggregate, ExecutableElement constructor) {
        var binding = constructor.getAnnotation(CreateOrUpdate.class);
        if (binding == null || constructor.getAnnotation(Create.class) == null) {
            return Optional.empty();
        }
        var matches = updatesNamed(aggregate, binding.update());
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }

    /**
     * Finds all update methods with a name.
     *
     * @param aggregate the aggregate
     * @param name the update method name
     * @return matching annotated methods
     */
    public static List<ExecutableElement> updatesNamed(AggregateManifest aggregate, String name) {
        return aggregate.methodsWith(Update.class).stream()
                .filter(method -> method.getSimpleName().contentEquals(name))
                .toList();
    }

    /**
     * Returns additional path-bound service keys in declaration order.
     *
     * @param constructor the create constructor
     * @param update the paired update method
     * @param parentName the parent field, if any
     * @return the path-bound keys other than the upsert lookup key
     */
    public static List<String> additionalKeys(ExecutableElement constructor, ExecutableElement update,
            Optional<String> parentName) {
        var binding = constructor.getAnnotation(CreateOrUpdate.class);
        var createKeys = PathVariables.extractFrom(RestEndpointSettings.resolve(constructor, Create.class).path());
        var updateKeys = PathVariables.extractFrom(RestEndpointSettings.resolve(update, Update.class).path());
        var keys = new LinkedHashSet<String>();
        constructor.getParameters().stream().map(parameter -> parameter.getSimpleName().toString())
                .filter(createKeys::contains).filter(name -> !name.equals(binding.lookupKey()))
                .filter(name -> parentName.filter(name::equals).isEmpty())
                .forEach(keys::add);
        update.getParameters().stream().map(parameter -> parameter.getSimpleName().toString())
                .filter(updateKeys::contains).filter(name -> !name.equals(binding.lookupKey()))
                .filter(name -> parentName.filter(name::equals).isEmpty())
                .forEach(keys::add);
        return List.copyOf(keys);
    }
}
