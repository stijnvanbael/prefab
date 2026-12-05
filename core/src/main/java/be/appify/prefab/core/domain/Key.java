package be.appify.prefab.core.domain;

import be.appify.prefab.core.api.Implementable;

/** Marker interface for aggregate key types. */
@Implementable
public interface Key<K extends Key<K>> {
}
