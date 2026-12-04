package rest.decimal;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Decimal;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record Invoice(
        @Id String id,
        @Version long version,
        @Decimal(precision = 12, scale = 2) BigDecimal amount,
        BigDecimal defaultAmount,
        @Digits(integer = 3, fraction = 1) BigDecimal explicitlyLimited,
        @Decimal(precision = 20, scale = 0) BigInteger counter,
        BigInteger defaultCounter,
        Double ratio) {

    @Create
    public Invoice(
            @Decimal(precision = 12, scale = 2) BigDecimal amount,
            BigDecimal defaultAmount,
            @Digits(integer = 3, fraction = 1) BigDecimal explicitlyLimited,
            @Decimal(precision = 20, scale = 0) BigInteger counter,
            BigInteger defaultCounter,
            Double ratio
    ) {
        this(UUID.randomUUID().toString(), 0L, amount, defaultAmount, explicitlyLimited, counter, defaultCounter, ratio);
    }
}
