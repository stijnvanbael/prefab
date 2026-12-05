package be.appify.prefab.core.domain;

import be.appify.prefab.core.annotations.PartitioningKey;
import be.appify.prefab.core.api.Implementable;

@Implementable
public interface Keyed<K> {
    @PartitioningKey
    K key();
}
