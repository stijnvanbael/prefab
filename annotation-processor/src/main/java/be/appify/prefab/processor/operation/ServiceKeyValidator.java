package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
import be.appify.prefab.core.annotations.operation.Parent;
import be.appify.prefab.core.annotations.operation.ServiceKey;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.api.PrefabInternal;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.util.ElementFilter;
import javax.tools.Diagnostic;

/** Validates service-key declarations independently of frontend selection. */
@PrefabInternal
public final class ServiceKeyValidator {
    private ServiceKeyValidator() {
    }

    /**
     * Reports invalid service keys before generating application or frontend code.
     *
     * @param environment current processing round
     * @param processingEnvironment compiler services
     * @return whether the declarations are valid
     */
    public static boolean validate(RoundEnvironment environment, ProcessingEnvironment processingEnvironment) {
        var valid = true;
        for (var element : environment.getElementsAnnotatedWith(ServiceKey.class)) {
            if (!(element instanceof VariableElement parameter)
                    || !(parameter.getEnclosingElement() instanceof ExecutableElement operation)
                    || (operation.getAnnotation(Create.class) == null && operation.getAnnotation(Update.class) == null)) {
                processingEnvironment.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "[@ServiceKey] may only annotate an @Create or @Update parameter.", element);
                valid = false;
                continue;
            }
            var paired = isPaired(operation);
            if (!paired && !processingEnvironment.getTypeUtils().isSameType(parameter.asType(),
                    processingEnvironment.getElementUtils().getTypeElement("java.lang.String").asType())) {
                processingEnvironment.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "[@ServiceKey] standalone operation keys must be String.", parameter);
                valid = false;
            }
            if (!paired && operation.getAnnotation(Update.class) != null
                    && parameter.getSimpleName().contentEquals("id")) {
                processingEnvironment.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "[@ServiceKey] 'id' conflicts with the generated update identifier.", parameter);
                valid = false;
            }
            var name = parameter.getSimpleName().toString();
            if (ServiceKeys.isReserved(name)) {
                processingEnvironment.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "[@ServiceKey] '" + name + "' is reserved by generated code.", parameter);
                valid = false;
            }
            if (operation.getEnclosingElement() instanceof TypeElement owner
                    && conflictsWithParent(owner, name, processingEnvironment)) {
                processingEnvironment.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "[@ServiceKey] '" + name + "' conflicts with the generated parent identifier.", parameter);
                valid = false;
            }
        }
        return valid;
    }

    private static boolean conflictsWithParent(TypeElement owner, String name,
            ProcessingEnvironment processingEnvironment) {
        var fieldConflict = ElementFilter.fieldsIn(owner.getEnclosedElements()).stream()
                .filter(field -> field.getAnnotation(Parent.class) != null)
                .anyMatch(field -> matchesParent(name, field.getSimpleName().toString()));
        return fieldConflict || inheritedParentConflict(owner, name, processingEnvironment);
    }

    private static boolean inheritedParentConflict(TypeElement owner, String name,
            ProcessingEnvironment processingEnvironment) {
        var matchesInheritedParent = processingEnvironment.getTypeUtils().directSupertypes(owner.asType()).stream()
                .map(processingEnvironment.getTypeUtils()::asElement)
                .filter(TypeElement.class::isInstance)
                .map(TypeElement.class::cast)
                .anyMatch(parent -> {
                    var matchesParentHere = parent.getAnnotation(Aggregate.class) != null
                            && ElementFilter.methodsIn(parent.getEnclosedElements()).stream()
                            .filter(method -> method.getAnnotation(Parent.class) != null)
                            .anyMatch(method -> matchesParent(name, method.getSimpleName().toString()));
                    return matchesParentHere || inheritedParentConflict(parent, name, processingEnvironment);
                });
        return matchesInheritedParent;
    }

    private static boolean matchesParent(String name, String parent) {
        return name.equals(parent) || name.equals(parent + "Id");
    }

    private static boolean isPaired(ExecutableElement operation) {
        if (operation.getAnnotation(CreateOrUpdate.class) != null) {
            return true;
        }
        if (operation.getAnnotation(Update.class) == null
                || !(operation.getEnclosingElement() instanceof TypeElement owner)) {
            return false;
        }
        return ElementFilter.constructorsIn(owner.getEnclosedElements()).stream()
                .map(constructor -> constructor.getAnnotation(CreateOrUpdate.class))
                .anyMatch(binding -> binding != null && operation.getSimpleName().contentEquals(binding.update()));
    }
}
