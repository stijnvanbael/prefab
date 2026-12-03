package dbmigration.decimal;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.DbMigration;
import be.appify.prefab.core.annotations.Decimal;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import java.math.BigDecimal;
import java.math.BigInteger;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@DbMigration
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
public record Invoice(
        @Id String id,
        @Version long version,
        @Decimal(precision = 12, scale = 2) BigDecimal amount,
        BigDecimal defaultAmount,
        Double ratio,
        Float weight,
        BigInteger counter,
        @Decimal(precision = 20, scale = 0) BigInteger bigCounter) {}
