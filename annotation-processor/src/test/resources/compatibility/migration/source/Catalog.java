package compatibility.migration;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.DbMigration;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.Indexed;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

/**
 * A model that exercises the generation rules the compatibility policy freezes: column types, nullability, indexes,
 * value types, nested values and child tables. Its migration is frozen in {@code frozen/V1__generated.sql}.
 */
@Aggregate
@DbMigration
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
public record Catalog(
        @Id Reference<Catalog> id,
        @Version long version,
        @Filter @NotNull String name,
        @Indexed(unique = true) @NotNull String sku,
        @Nullable String description,
        int stock,
        boolean active,
        @NotNull BigDecimal price,
        @NotNull Instant createdAt,
        @NotNull Status status,
        @NotNull Address address,
        @NotNull List<Entry> entries
) {
    public enum Status {
        DRAFT, PUBLISHED
    }

    public record Address(@NotNull String street, @NotNull String city) {
    }

    public record Entry(@NotNull String label, int quantity, @NotNull List<Note> notes) {
    }

    public record Note(@NotNull String text) {
    }
}
