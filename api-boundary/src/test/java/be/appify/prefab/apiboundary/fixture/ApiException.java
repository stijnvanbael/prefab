package be.appify.prefab.apiboundary.fixture;

/** An open API exception, which applications may extend. */
public class ApiException extends RuntimeException {
    public ApiException(String message) {
        super(message);
    }
}
