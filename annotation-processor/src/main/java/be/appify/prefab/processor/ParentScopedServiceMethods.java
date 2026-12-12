package be.appify.prefab.processor;

import be.appify.prefab.core.problem.NotFoundException;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.ParentRef;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.lang.model.element.Modifier;

/**
 * Adds parent-scoped overloads to the service of a child aggregate.
 *
 * <p>Each operation that addresses an existing child by id (get by id, update, delete) gets an overload that takes the
 * parent id first and treats a child of another parent as not found: {@code Optional.empty()} for lookups and updates,
 * a {@link NotFoundException} for delete. Downloads and streams look the aggregate up by id, so they are scoped by the
 * lookup overload. The unscoped methods stay as they are, so existing callers keep working (decision-009), and every
 * frontend gets the same scoping without repeating the check (decision-016, gap G3).
 */
final class ParentScopedServiceMethods {
    private static final String ID = "id";

    /**
     * Adds the parent-scoped overloads of the operations that the service already contains.
     *
     * @param service   the service being written, with the methods that the plugins contributed
     * @param aggregate the operations of the aggregate
     */
    void addTo(TypeSpec.Builder service, AggregateOperations aggregate) {
        aggregate.parent().ifPresent(parent -> {
            var existing = service.build().methodSpecs();
            scopedMethodNames(aggregate).stream()
                    .flatMap(name -> existing.stream().filter(method -> isScopable(method, name)))
                    .map(method -> overload(method, parent, aggregate.simpleName()))
                    .flatMap(Optional::stream)
                    .forEach(service::addMethod);
        });
    }

    private static Set<String> scopedMethodNames(AggregateOperations aggregate) {
        return aggregate.operations().stream()
                .filter(ParentScopedServiceMethods::addressesExistingAggregate)
                .map(operation -> operation.service().method())
                .collect(Collectors.toSet());
    }

    private static boolean addressesExistingAggregate(Operation operation) {
        return operation instanceof Operation.GetById
                || operation instanceof Operation.Update
                || operation instanceof Operation.AsyncUpdate
                || operation instanceof Operation.Delete;
    }

    private static boolean isScopable(MethodSpec method, String name) {
        return method.name().equals(name)
                && !method.parameters().isEmpty()
                && method.parameters().getFirst().name().equals(ID)
                && method.parameters().getFirst().type().equals(ClassName.get(String.class));
    }

    private static Optional<MethodSpec> overload(MethodSpec method, ParentRef parent, String aggregateName) {
        var notFound = notFound(method.returnType(), aggregateName);
        if (notFound.isEmpty()) {
            return Optional.empty();
        }
        var parentId = ParameterSpec.builder(String.class, parent.idParameter()).build();
        var arguments = method.parameters().stream().map(ParameterSpec::name).collect(Collectors.joining(", "));
        return Optional.of(MethodSpec.methodBuilder(method.name())
                .addModifiers(Modifier.PUBLIC)
                .returns(method.returnType())
                .addParameters(Stream.concat(Stream.of(parentId), method.parameters().stream()).toList())
                .addJavadoc("Variant of {@code $N} that treats an aggregate of another parent as not found.\n",
                        method.name())
                .beginControlFlow("if (!$N($N, $N))", ParentBindings.BELONGS_TO_PARENT, parentId, ID)
                .addStatement(notFound.orElseThrow())
                .endControlFlow()
                .addStatement(method.returnType().equals(TypeName.VOID) ? "$N($L)" : "return $N($L)",
                        method.name(), arguments)
                .build());
    }

    private static Optional<CodeBlock> notFound(TypeName returnType, String aggregateName) {
        if (returnType.equals(TypeName.VOID)) {
            return Optional.of(CodeBlock.of("throw new $T($S + $N)", NotFoundException.class,
                    aggregateName + " with id ", ID));
        }
        if (returnType instanceof ParameterizedTypeName type && type.rawType().equals(ClassName.get(Optional.class))) {
            return Optional.of(CodeBlock.of("return $T.empty()", Optional.class));
        }
        return Optional.empty();
    }
}
