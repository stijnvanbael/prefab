package be.appify.prefab.processor.owner;

import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.problem.NotFoundException;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.VariableManifest;
import com.palantir.javapoet.CodeBlock;
import org.springframework.data.domain.Page;
import java.util.Arrays;
import java.util.List;

/**
 * Code that scopes the generated service operations to the current owner, shared by every service writer so that no
 * operation can forget the predicate.
 *
 * <p>The generated service holds a private {@code ownerScope()} method (written by {@link OwnerPlugin}); the snippets
 * below call it. The scope is resolved on every call so that it always reflects the current request.</p>
 */
public final class OwnerScoping {

    private OwnerScoping() {
    }

    /**
     * Name of the generated service method that resolves the current scope.
     */
    public static final String SCOPE_METHOD = "ownerScope()";

    /**
     * The authorities that bypass scoping for the aggregate, as a Java expression.
     *
     * @param owner the owner field
     * @return a {@code List.of(...)} expression
     */
    static CodeBlock bypassAuthorities(VariableManifest owner) {
        var authorities = Arrays.stream(owner.element().getAnnotation(Owner.class).bypassAuthorities())
                .map(authority -> CodeBlock.of("$S", authority))
                .collect(CodeBlock.joining(", "));
        return CodeBlock.of("$T.of($L)", List.class, authorities);
    }

    /**
     * The identifier of the owner stored in a field of a loaded aggregate.
     *
     * @param owner the owner field
     * @param variable the name of the variable that holds the aggregate
     * @return the expression yielding the owner identifier as a string
     */
    static CodeBlock ownerIdOf(VariableManifest owner, String variable) {
        return isReference(owner)
                ? CodeBlock.of("$N.$N().id()", variable, owner.name())
                : CodeBlock.of("$N.$N()", variable, owner.name());
    }

    /**
     * A {@code .filter(...)} step that keeps only the aggregates the current principal may reach.
     *
     * @param manifest the aggregate
     * @param variable the lambda parameter name
     * @return the filter step, or an empty block when the aggregate has no owner
     */
    public static CodeBlock filter(AggregateManifest manifest, String variable) {
        return manifest.ownerField()
                .map(owner -> CodeBlock.of("\n.filter($N -> $L.permits($L))", variable, SCOPE_METHOD,
                        ownerIdOf(owner, variable)))
                .orElseGet(() -> CodeBlock.of(""));
    }

    /**
     * A guard that answers not found when the loaded aggregate is not reachable.
     *
     * @param manifest the aggregate
     * @param lookupVar the variable holding the requested identifier
     * @return the guard statement, or an empty block when the aggregate has no owner
     */
    public static CodeBlock guard(AggregateManifest manifest, String lookupVar) {
        return manifest.ownerField()
                .map(owner -> CodeBlock.of("""
                        if (!$L.permits($L)) {
                            throw new $T($S + $N);
                        }
                        """, SCOPE_METHOD, ownerIdOf(owner, "aggregate"), NotFoundException.class,
                        manifest.simpleName() + " with id ", lookupVar))
                .orElseGet(() -> CodeBlock.of(""));
    }

    /**
     * The value of the owner field for a record that is being created.
     *
     * @param owner the owner field
     * @return the expression that resolves the current owner, rejecting anonymous principals
     */
    public static CodeBlock newOwnerValue(VariableManifest owner) {
        return isReference(owner)
                ? CodeBlock.of("$T.fromId(ownerContextProvider.requireOwnerId())", Reference.class)
                : CodeBlock.of("ownerContextProvider.requireOwnerId()");
    }

    /**
     * The value of the owner field in the example used by a list query.
     *
     * @param owner the owner field
     * @return an expression that is {@code null} when the query must not be restricted to one owner
     */
    public static CodeBlock queryOwnerValue(VariableManifest owner) {
        return isReference(owner)
                ? CodeBlock.of("$L.restrictedTo().<$T>map($T::fromId).orElse(null)", SCOPE_METHOD,
                owner.type().asTypeName(), Reference.class)
                : CodeBlock.of("$L.restrictedTo().orElse(null)", SCOPE_METHOD);
    }

    /**
     * The statement that skips a list query when the principal may reach no record.
     *
     * @param manifest the aggregate
     * @return the statement, or an empty block when the aggregate has no owner
     */
    public static CodeBlock denyEmptyScope(AggregateManifest manifest) {
        return manifest.ownerField()
                .map(owner -> CodeBlock.of("""
                        if ($L.isDenied()) {
                            return $T.empty(pageable);
                        }
                        """, SCOPE_METHOD, Page.class))
                .orElseGet(() -> CodeBlock.of(""));
    }

    /**
     * Tells whether the owner field is a {@link Reference}.
     *
     * @param owner the owner field
     * @return {@code true} for a {@link Reference}
     */
    static boolean isReference(VariableManifest owner) {
        return owner.type().is(Reference.class);
    }
}
