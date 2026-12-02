package be.appify.prefab.apiboundary.fixture;

/** An API type that exposes only API types. */
public class CleanApi {
    public String name() {
        return "clean";
    }

    public CleanApi self() {
        return this;
    }
}
