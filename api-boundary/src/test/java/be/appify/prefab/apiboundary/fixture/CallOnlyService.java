package be.appify.prefab.apiboundary.fixture;

import be.appify.prefab.core.api.CallOnly;

/** An API abstract class that only Prefab extends. */
@CallOnly
public abstract class CallOnlyService {
    public abstract String name();
}
