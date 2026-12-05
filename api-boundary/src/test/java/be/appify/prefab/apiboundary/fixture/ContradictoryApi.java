package be.appify.prefab.apiboundary.fixture;

import be.appify.prefab.core.api.CallOnly;
import be.appify.prefab.core.api.Implementable;

/** An API interface that claims to be both implementable and call-only. */
@Implementable
@CallOnly
public interface ContradictoryApi {
    String name();
}
