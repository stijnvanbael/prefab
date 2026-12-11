package be.appify.prefab.test.inmemory.persistence.fixture;

import org.springframework.data.annotation.Id;

/** Aggregate with a tenant and an owner, which scope its autocomplete suggestions. */
public record ScopedProduct(@Id String id, String tenant, String owner, String name) {
}
