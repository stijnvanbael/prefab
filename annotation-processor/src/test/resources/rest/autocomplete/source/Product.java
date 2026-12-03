package rest.autocomplete;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Autocomplete;
import be.appify.prefab.core.annotations.operation.MatchStrategy;
import be.appify.prefab.core.annotations.operation.ScanMode;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
public record Product(
        @Id String id,
        @Version long version,
        @Autocomplete(scanMode = ScanMode.CONTAINS, matchStrategy = MatchStrategy.IGNORE_CASE) String name,
        @Autocomplete(limit = 7)
        @be.appify.prefab.core.annotations.rest.RestEndpoint(
                operation = Autocomplete.class, path = "/brands/search") String brand
) {
}
