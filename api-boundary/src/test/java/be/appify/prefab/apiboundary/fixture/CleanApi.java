package be.appify.prefab.apiboundary.fixture;

import be.appify.prefab.core.api.PrefabInternal;

/** An API type that exposes only API types. */
public class CleanApi {
    public String name() {
        return "clean";
    }

    public CleanApi self() {
        return this;
    }

    /** Public only for Prefab's own modules, so the API promise and the signature rule do not cover it. */
    @PrefabInternal
    public InternalHelper helperForPrefabModules() {
        return new InternalHelper();
    }
}
