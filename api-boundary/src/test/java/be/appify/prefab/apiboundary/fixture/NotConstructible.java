package be.appify.prefab.apiboundary.fixture;

/** An open API class that applications cannot subclass, because it has no visible constructor. */
public class NotConstructible {
    private NotConstructible() {
    }

    public static NotConstructible create() {
        return new NotConstructible();
    }
}
