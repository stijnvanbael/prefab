package rest.inheritedconstraints;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Decimal;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record Product(
        @Id String id,
        @Version long version,
        @NotBlank @Size(max = 40) String name,
        @NotNull @Positive @Decimal(precision = 12, scale = 2) BigDecimal price,
        @Nullable @Size(max = 100) String code,
        @NotNull @Min(1) Integer stock,
        @NotBlank String label) {

    @Create
    public Product(
            String name,
            BigDecimal price,
            @Nullable String code,
            @Min(5) Integer stock,
            @Nullable String label
    ) {
        this(UUID.randomUUID().toString(), 0L, name, price, code, stock, label);
    }

    @Update
    public Product reprice(BigDecimal price, long name) {
        return new Product(id, version, this.name, price, code, stock, label);
    }
}
