package be.appify.prefab.apiboundary.fixture;

import java.util.List;

/** An API type that leaks an internal type in a return type, a parameter type, a field and a supertype. */
public class LeakyApi extends InternalHelper {
    public final List<SupportHelper> support = List.of();

    public InternalHelper helper() {
        return new InternalHelper();
    }

    public void accept(InternalHelper helper) {
    }

    public <T extends SupportHelper> void bounded() {
    }

    // Not visible to applications, so not part of the signature.
    InternalHelper packagePrivate() {
        return new InternalHelper();
    }
}
