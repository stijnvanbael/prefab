package be.appify.prefab.processor.rest;

import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.operation.Access;
import java.util.List;
import javax.lang.model.element.TypeElement;

/** Validates the single access rule used by a polymorphic REST endpoint. */
public final class UnionSecurity {
    private UnionSecurity() {
    }

    /**
     * Rejects conflicting access rules before one subtype's rule can be applied to all others.
     *
     * @param context processing context
     * @param aggregate polymorphic aggregate declaring the endpoint
     * @param rules access rules of exposed variants on the endpoint
     * @return whether the endpoint's access rules agree
     */
    public static boolean validate(PrefabContext context, TypeElement aggregate, List<Security> rules) {
        var expressions = rules.stream().map(Access::of).map(Access::expression).distinct().toList();
        if (expressions.size() <= 1) {
            return true;
        }
        context.logError("Polymorphic REST operations sharing an endpoint must use the same security rule. "
                + "Use matching @Security settings or separate REST routes for the exposed variants.", aggregate);
        return false;
    }
}
