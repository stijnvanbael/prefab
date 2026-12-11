package be.appify.prefab.processor.rest.getlist;

import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.VariableManifest;
import be.appify.prefab.processor.owner.OwnerScoping;
import com.palantir.javapoet.CodeBlock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The server-side scope fields (tenant, owner) of an aggregate and the expression that fills each of them in the
 * example of a list query. A scope value that is {@code null} leaves the field out of the query, which is how a
 * bypassing principal or a missing tenant sees everything; a denied owner scope never gets that far because the
 * list method returns an empty page first.
 *
 * @param values the value expression of each scope field, by field name
 */
record ScopeFields(Map<String, CodeBlock> values) {

    private static final CodeBlock TENANT_VALUE = CodeBlock.of("tenantContextProvider.currentTenantId().orElse(null)");

    static ScopeFields of(AggregateManifest manifest) {
        var values = new LinkedHashMap<String, CodeBlock>();
        manifest.tenantIdField().ifPresent(tenant -> values.put(tenant.name(), TENANT_VALUE));
        manifest.ownerField().ifPresent(owner -> values.put(owner.name(), OwnerScoping.queryOwnerValue(owner)));
        return new ScopeFields(Map.copyOf(values));
    }

    static ScopeFields tenant(VariableManifest tenant) {
        return new ScopeFields(Map.of(tenant.name(), TENANT_VALUE));
    }

    boolean isEmpty() {
        return values.isEmpty();
    }

    Set<String> names() {
        return values.keySet();
    }
}
