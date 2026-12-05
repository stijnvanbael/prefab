package be.appify.prefab.apiboundary.fixture;

import be.appify.prefab.core.api.Implementable;

/** An API interface that applications implement. */
@Implementable
public interface ImplementableSpi {
    String name();
}
