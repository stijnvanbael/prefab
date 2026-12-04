package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.api.PrefabInternal;
import java.util.HashMap;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.util.ElementFilter;
import javax.tools.Diagnostic;

/** Validates frontend-neutral create-or-update declarations before generation. */
@PrefabInternal
public final class CreateOrUpdateValidator {
    private CreateOrUpdateValidator() {
    }

    /**
     * Reports malformed pairs independently of frontend selection.
     *
     * @param environment current processing round
     * @param processingEnvironment compiler services
     * @return whether the declarations are valid
     */
    public static boolean validate(RoundEnvironment environment, ProcessingEnvironment processingEnvironment) {
        var valid = true;
        var pairCounts = new HashMap<TypeElement, Integer>();
        for (var element : environment.getElementsAnnotatedWith(CreateOrUpdate.class)) {
            if (!(element instanceof ExecutableElement constructor)
                    || !(constructor.getEnclosingElement() instanceof TypeElement owner)) {
                processingEnvironment.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "[@CreateOrUpdate] may only annotate an aggregate constructor.", element);
                valid = false;
                continue;
            }
            var pairNumber = pairCounts.merge(owner, 1, Integer::sum);
            if (pairNumber > 1) {
                processingEnvironment.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "[@CreateOrUpdate] only one create-or-update constructor is supported per aggregate.",
                        constructor);
                valid = false;
            }
            if (constructor.getAnnotation(Create.class) == null) {
                processingEnvironment.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "[@CreateOrUpdate] the constructor must also declare @Create.", constructor);
                valid = false;
                continue;
            }

            var binding = constructor.getAnnotation(CreateOrUpdate.class);
            var updates = ElementFilter.methodsIn(owner.getEnclosedElements())
                    .stream()
                    .filter(method -> method.getModifiers().contains(Modifier.PUBLIC))
                    .filter(method -> method.getAnnotation(Update.class) != null)
                    .filter(method -> method.getSimpleName().contentEquals(binding.update()))
                    .toList();
            if (updates.size() != 1) {
                processingEnvironment.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "[@CreateOrUpdate] update must name exactly one @Update method.", constructor);
                valid = false;
            }
            var lookupKey = binding.lookupKey();
            if (lookupKey.isBlank() || constructor.getParameters().stream()
                    .map(VariableElement::getSimpleName)
                    .noneMatch(name -> name.contentEquals(lookupKey))) {
                processingEnvironment.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "[@CreateOrUpdate] lookupKey must name a create constructor parameter.", constructor);
                valid = false;
            }
            if (ServiceKeys.isReserved(lookupKey)) {
                processingEnvironment.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "[@CreateOrUpdate] lookupKey '" + lookupKey + "' is reserved by generated code.", constructor);
                valid = false;
            }
        }
        return valid;
    }
}
