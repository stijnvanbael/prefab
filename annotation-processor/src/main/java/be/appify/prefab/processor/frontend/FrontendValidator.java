package be.appify.prefab.processor.frontend;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Download;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Streaming;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.operation.ViewOf;
import be.appify.prefab.core.api.PrefabInternal;
import java.lang.annotation.Annotation;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import javax.annotation.processing.Messager;
import javax.annotation.processing.RoundEnvironment;
import javax.tools.Diagnostic;

/**
 * Rejects ids in {@code frontends = ...} that no frontend on the processor path declares, and invalid
 * {@code prefab.frontend.<id>.default} options. A typo or a missing dependency must never silently hide an operation.
 */
@PrefabInternal
public final class FrontendValidator {

    private record Declaration<A extends Annotation>(Class<A> type, Function<A, String[]> frontends) {
        void validate(RoundEnvironment environment, Frontends frontends, Messager messager) {
            environment.getElementsAnnotatedWith(type).forEach(element ->
                    Arrays.stream(element.getAnnotationsByType(type))
                            .flatMap(annotation -> Arrays.stream(this.frontends.apply(annotation)))
                            .filter(id -> !frontends.ids().contains(id))
                            .distinct()
                            .forEach(id -> messager.printMessage(Diagnostic.Kind.ERROR,
                                    "[@%s] %s: %s".formatted(type.getSimpleName(), element.getSimpleName(),
                                            frontends.unknownIdMessage(id)),
                                    element)));
        }
    }

    private static final List<Declaration<?>> DECLARATIONS = List.of(
            new Declaration<>(Aggregate.class, Aggregate::frontends),
            new Declaration<>(Create.class, Create::frontends),
            new Declaration<>(Update.class, Update::frontends),
            new Declaration<>(Delete.class, Delete::frontends),
            new Declaration<>(GetById.class, GetById::frontends),
            new Declaration<>(GetList.class, GetList::frontends),
            new Declaration<>(Download.class, Download::frontends),
            new Declaration<>(Streaming.class, Streaming::frontends),
            new Declaration<>(Autocomplete.class, Autocomplete::frontends),
            new Declaration<>(ViewOf.class, ViewOf::frontends));

    private FrontendValidator() {
    }

    /**
     * Reports every unknown frontend id of the annotated elements in a round, as a compile error on the element.
     *
     * @param environment the round
     * @param frontends   the frontends on the processor path
     * @param messager    receives the errors
     */
    public static void validate(RoundEnvironment environment, Frontends frontends, Messager messager) {
        DECLARATIONS.forEach(declaration -> declaration.validate(environment, frontends, messager));
    }

    /**
     * Reports invalid {@code prefab.frontend.<id>.default} options as compile errors.
     *
     * @param frontends the frontends on the processor path
     * @param messager  receives the errors
     */
    public static void validateOptions(Frontends frontends, Messager messager) {
        frontends.problems().forEach(problem -> messager.printMessage(Diagnostic.Kind.ERROR, problem));
    }
}
