package be.appify.prefab.processor.owner;

import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.owner.OwnerContextProvider;
import be.appify.prefab.core.owner.OwnerScope;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.PrefabPlugin;
import be.appify.prefab.processor.VariableManifest;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import java.util.List;
import java.util.Set;
import javax.lang.model.element.Modifier;

/**
 * Plugin that provides owner-scoped records via the {@link Owner} annotation.
 *
 * <p>This plugin:</p>
 * <ul>
 *   <li>validates the {@code @Owner} field: one per aggregate, non-null, a {@code String} or {@link Reference}, not
 *       part of a request record, and not on a polymorphic aggregate;</li>
 *   <li>injects {@link OwnerContextProvider} into the generated service and adds the private {@code ownerScope()}
 *       method that the service writers call, through {@link OwnerScoping}, to scope every operation.</li>
 * </ul>
 */
public class OwnerPlugin implements PrefabPlugin {

    private PrefabContext context;

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
    }

    @Override
    public Set<TypeName> getServiceDependencies(AggregateManifest manifest) {
        return manifest.ownerField().isPresent()
                ? Set.of(ClassName.get(OwnerContextProvider.class))
                : Set.of();
    }

    @Override
    public void writeService(AggregateManifest manifest, TypeSpec.Builder builder) {
        manifest.ownerField().ifPresent(owner -> builder.addMethod(MethodSpec.methodBuilder("ownerScope")
                .addModifiers(Modifier.PRIVATE)
                .returns(OwnerScope.class)
                .addStatement("return ownerContextProvider.scope($L)", OwnerScoping.bypassAuthorities(owner))
                .build()));
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> manifests, List<PolymorphicAggregateManifest> polymorphic) {
        manifests.forEach(this::validate);
        polymorphic.forEach(this::rejectOnPolymorphic);
    }

    private void rejectOnPolymorphic(PolymorphicAggregateManifest polymorphic) {
        polymorphic.subtypes().stream()
                .filter(subtype -> subtype.ownerField().isPresent())
                .forEach(subtype -> context.logError(
                        "[@Owner] " + subtype.ownerField().orElseThrow().name()
                                + ": owner scoping is not supported on polymorphic aggregates.\n"
                                + "Suggested fix: remove @Owner from the subtypes of " + polymorphic.simpleName(),
                        subtype.ownerField().orElseThrow().element()));
    }

    private void validate(AggregateManifest manifest) {
        var ownerFields = manifest.fields().stream()
                .filter(field -> field.hasAnnotation(Owner.class))
                .toList();
        if (ownerFields.isEmpty()) {
            return;
        }
        var owner = ownerFields.getFirst();
        if (ownerFields.size() > 1) {
            fail(ownerFields.get(1), "only one @Owner field is allowed per aggregate.",
                    "remove @Owner from all but one field");
            return;
        }
        if (!owner.type().is(String.class) && !owner.type().is(Reference.class)) {
            fail(owner, "the owner field must be a String or a Reference.",
                    "change the type of this field to String or Reference");
            return;
        }
        if (owner.nullable()) {
            fail(owner, "the owner field must not be nullable; it is always required by the framework.",
                    "remove the @Nullable annotation from this field");
            return;
        }
        rejectInRequests(manifest, owner.name());
    }

    private void rejectInRequests(AggregateManifest manifest, String ownerName) {
        manifest.constructorsWith(Create.class).forEach(constructor -> constructor.getParameters().stream()
                .filter(parameter -> parameter.getSimpleName().contentEquals(ownerName))
                .findFirst()
                .ifPresent(parameter -> context.logError(message(ownerName,
                                "the owner field must not appear in @Create constructor. The framework populates it "
                                        + "from the authenticated principal.",
                                "remove this parameter from the constructor"),
                        parameter)));
        manifest.methodsWith(Update.class).forEach(method -> method.getParameters().stream()
                .filter(parameter -> parameter.getSimpleName().contentEquals(ownerName))
                .findFirst()
                .ifPresent(parameter -> context.logError(message(ownerName,
                                "the owner field must not appear in @Update method. A record cannot change owner.",
                                "remove this parameter from the method"),
                        parameter)));
    }

    private void fail(VariableManifest field, String problem, String fix) {
        context.logError(message(field.name(), problem, fix), field.element());
    }

    private static String message(String field, String problem, String fix) {
        return "[@Owner] " + field + ": " + problem + "\nSuggested fix: " + fix;
    }
}
