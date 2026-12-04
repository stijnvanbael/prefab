package be.appify.prefab.processor;

import be.appify.prefab.core.api.PrefabInternal;

import static org.apache.commons.text.WordUtils.uncapitalize;

/** Names used by generated parent-scoped service bindings. */
@PrefabInternal
public final class ParentBindings {
    /** Name of the service method that verifies parent ownership. */
    public static final String BELONGS_TO_PARENT = "belongsToParent";

    private ParentBindings() {
    }

    /**
     * Returns the id parameter name for a parent field.
     *
     * @param parent the parent field
     * @return the parent id parameter name
     */
    public static String idParameter(VariableManifest parent) {
        var name = uncapitalize(parent.name());
        return name.length() > 2 && name.endsWith("Id") ? name : name + "Id";
    }
}
