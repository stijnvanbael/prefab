package be.appify.prefab.test.inmemory.persistence.fixture;

import be.appify.prefab.core.annotations.operation.AutocompleteQuery;
import be.appify.prefab.core.annotations.operation.MatchStrategy;
import be.appify.prefab.core.annotations.operation.ScanMode;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

/** Autocomplete methods that are scoped to a tenant and an owner, as the processor generates them. */
public interface ScopedProductRepository extends CrudRepository<ScopedProduct, String> {

    @AutocompleteQuery(property = "name", scanMode = ScanMode.PREFIX, matchStrategy = MatchStrategy.IGNORE_CASE,
            scope = {"tenant", "owner"})
    @Query("SELECT DISTINCT name FROM scoped_product")
    List<String> autocompleteByName(@Param("query") String query, @Param("scope0") String tenant,
            @Param("scope1") String owner, @Param("limit") int limit, @Param("offset") long offset);

    @AutocompleteQuery(property = "name", scanMode = ScanMode.PREFIX, matchStrategy = MatchStrategy.IGNORE_CASE,
            scope = {"owner"})
    List<String> autocompleteByNameForOwner(String query, String owner, Pageable pageable);
}
