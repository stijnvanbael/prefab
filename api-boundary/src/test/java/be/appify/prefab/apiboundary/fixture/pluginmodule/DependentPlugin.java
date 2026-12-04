package be.appify.prefab.apiboundary.fixture.pluginmodule;

import be.appify.prefab.apiboundary.fixture.CleanApi;
import be.appify.prefab.apiboundary.fixture.InternalHelper;

/** Depends on an internal type, on an internal member of an API type, and on API only. */
public class DependentPlugin {
    private final CleanApi api = new CleanApi();

    String apiOnly() {
        return api.self().name();
    }

    Object internalType() {
        return new InternalHelper();
    }

    Object internalMember() {
        return api.helperForPrefabModules();
    }
}
