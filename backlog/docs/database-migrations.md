# Database Migration Lifecycle

**Part of the [Prefab Developer Guide](developer-guide.md)**

This guide explains what Prefab generates, what Flyway executes, and what remains the application's responsibility.
The PostgreSQL and MongoDB migration paths are different; do not apply the behavior of one backend to the other.

## PostgreSQL: generated SQL and Flyway

### Generation, versioning, and execution

When Spring Data JDBC is on the annotation-processor classpath, Prefab derives the desired relational schema from
aggregate roots. Migration generation is enabled by default; `@DbMigration(enabled = false)` opts an aggregate out.
Prefab compares that model with the schema reconstructed by replaying the versioned SQL files it finds on the compile
classpath. It reads `V{n}__*.sql` files in version order, including files named `__manual` or `__baseline`, and
parses their schema statements to build the prior state. It does **not** connect to a database, query
`flyway_schema_history`, or know whether a script has actually been applied. Here, "baseline reconstruction" means
replaying migration SQL into the processor's in-memory schema model; it is not Flyway's `baseline` operation.
Suffixes such as `__baseline` are ordinary filename labels and receive no special treatment.

During replay, Prefab validates supported schema transitions against the state produced by earlier statements, including
statements earlier in the same migration. Compilation rejects duplicate table, column, index, and supported named
constraint definitions; table or column renames to occupied names; and unguarded drops of missing tables, columns,
indexes, or supported named constraints. Index and key declarations are checked for modeled local columns and
foreign-key referenced tables and columns. For an optional operation, PostgreSQL guards such as `IF EXISTS` and
`IF NOT EXISTS` are treated as no-ops when their target already has the requested state; replay keeps the prior
definition rather than replacing it.

These checks use only schema facts reconstructed from versioned SQL and do not connect to PostgreSQL, inspect existing
data, validate DML, or guarantee that arbitrary PostgreSQL SQL will execute. Prefab models table/column operations,
indexes, primary keys, and supported foreign keys; it does not inspect arbitrary index expressions. DML statements
are ignored for schema replay. A schema-changing statement the parser cannot parse or model stops compilation with
a diagnostic that names the migration and offending statement. A supported statement that is invalid for the
reconstructed state is reported separately, with the replay conflict and guidance to check the prerequisite objects
and order in earlier versioned migrations. Neither diagnostic establishes whether a file is missing, misordered, or
otherwise unavailable to the processor; keep the versioned migration history complete and compile after changing it.
See [migration replay diagnostics](troubleshooting.md#migration-replay-fails-during-compilation) for how to act on
each category.

If there is a schema delta, the annotation processor writes one file for the discovered aggregate changes to
`db/migration/V{next}__generated.sql` in compiler output (normally `target/classes/db/migration/`). The first version
is `V1`; each later generated version is one higher than the highest versioned SQL migration found. No delta means
no generated file. This is compile-time generation, not execution. Package the compiled resources with the
application; Spring Boot's Flyway integration executes pending versioned migrations at application startup.

Generated SQL is a proposal, not a deployment plan. For reviewable, durable migration history, copy the generated
script into `src/main/resources/db/migration/` under a unique versioned name (keep the `__generated` suffix, see
[hand-written migrations](#hand-written-migrations-for-managed-tables)) and commit it before deployment. Treat
that source-controlled file as immutable once applied. The generator reconstructs schema state from these files on
subsequent builds, so retain every migration needed to describe the schema. Manual and generated SQL can coexist in
the same Flyway directory; avoid making the same schema change in both.

This reconstruction is only as useful as the SQL parser's understanding of the scripts. Keep schema-changing
manual SQL compatible with the migration parser and compile after adding it. A Flyway-valid statement that the
processor cannot interpret can prevent generation; a supported statement that fails replay validation means the
current reconstructed history does not satisfy its prerequisite. A clean build and review of the generated delta
are essential.
Inline column-level `REFERENCES` clauses are replayed as foreign keys too, so a later unrelated model change does
not add the same parent-reference constraint again.

### Hand-written migrations for managed tables

Prefab reports a hand-written versioned migration that creates, alters or drops a table it manages for an aggregate
(or creates an index on it) as a warning, because the schema of those tables is meant to follow the model; see
[Generated Artefacts: Hand-Written Code Checks](generated-artefacts.md#613-hand-written-code-checks). A migration is
not reported when:

- its name ends in `generated`, `manual` or `baseline` (for example `V3__generated.sql`,
  `V4__drop_legacy_column_manual.sql`, `V1__baseline.sql`), or
- it contains the comment `-- prefab:manual`, or
- it only changes data (`INSERT`, `UPDATE`, `DELETE`) or only touches tables Prefab does not manage.

Keep the `__generated` suffix when you copy a generated script into `src/main/resources/db/migration/`, and mark DDL
that the model cannot express (for example changing a column default, see below) as manual. Silence everything with
`-Aprefab.plugin.handwrittencode.enabled=false`, or raise the finding to an error with
`-Aprefab.handwritten.severity=error`.

### Reading and reviewing the generated delta

For example, a model with a product name might start as:

```java
@Aggregate
public record Product(@Id Reference<Product> id, @Version long version, String name) {}
```

The initial migration creates the table and columns. Later model edits produce changes like these (identifiers and
types follow the actual fields):

| Model change | Typical generated change |
|---|---|
| Add nullable `String description` | `ALTER TABLE "product" ADD COLUMN "description" VARCHAR (255);` |
| Rename `name` to `displayName` and annotate the new field `@DbRename("name")` | `ALTER TABLE "product" RENAME COLUMN "name" TO "display_name";` |
| Remove a persisted field | `ALTER TABLE` with `DROP COLUMN`; removing an aggregate can produce `DROP TABLE` |
| Change a field's SQL type | `ALTER COLUMN ... TYPE ... USING CAST(...)` |
| Make a nullable field non-null | Add/set the specified default, then `SET NOT NULL`; see the rollout notes below |
| Make a non-null field nullable | `ALTER COLUMN ... DROP NOT NULL` |
| Add/remove an `@Indexed` field index | `CREATE INDEX` / `DROP INDEX` |

`@DbRename` is a migration hint: without it, a renamed field is treated as a removal plus an addition, which can
discard data. The same annotation on an aggregate type signals a table rename. Nested record values are flattened
into column names such as `address_city`; a `@DbRename` on a nested field is resolved against that flattened name.
Lists of nested record values are stored in child tables. Prefab generates the parent-reference foreign key and
index for these tables; inspect the emitted constraint and table names when reviewing a change.

For example:

```java
@Aggregate
public record Order(
        @Id Reference<Order> id,
        @Version long version,
        @NotNull List<OrderLine> lines
) {
    public record OrderLine(@NotNull String productId, int quantity) {}
}
```

The generated child-table migration contains a parent-reference foreign key and an index for that reference:

```sql
CREATE TABLE "order_order_line" (
  "order" VARCHAR (255) NOT NULL REFERENCES "order"("id"),
  "product_id" VARCHAR (255) NOT NULL,
  "quantity" INT NOT NULL,
  "order_key" INT NOT NULL,
  PRIMARY KEY("order", "order_key")
);
CREATE INDEX "order_order_line_order_ix" ON "order_order_line" ("order");
```

For a nested value `Address(String city, String country)` on `Product`, Prefab flattens the fields to
`address_city` and `address_country`. Renaming the nested component with `@DbRename("oldCity") String city`
produces `ALTER TABLE "product" RENAME COLUMN "address_old_city" TO "address_city";`.

Use `@DbDefaultValue` when a new non-null column needs a SQL default or when making an existing nullable column
non-null:

```java
@DbDefaultValue("pending")
@NotNull
String status
```

When a new non-null field is added to a released schema without `@DbDefaultValue`, compilation fails and the
diagnostic is attached to that field:

```
Cannot add a NOT NULL column [stock] without a default value. Annotate the corresponding field with @DbDefaultValue
to specify it.
```

The value is quoted according to the column type. For a populated table, a generated default is not a substitute for
a domain-specific backfill or a staged rollout. A change to the default on an existing column by itself is not
currently emitted as an `ALTER COLUMN` change; write and review a manual SQL migration for that case. Likewise,
perform data transformations in explicit manual migrations, not in generated schema diffs.

For example, changing an existing nullable `status` field to `@NotNull` with this default generates:

```sql
ALTER TABLE "product"
ALTER COLUMN status SET DEFAULT 'pending',
ALTER COLUMN status SET NOT NULL;
```

Changing a `String price` to `BigDecimal price` generates a type conversion in this form:

```sql
ALTER TABLE "product"
ALTER COLUMN price TYPE DECIMAL (19, 4) USING CAST(price AS DECIMAL (19, 4));
```

Changing `@Decimal(precision = 12, scale = 2)` to `@Decimal(precision = 14, scale = 3)` generates the same kind of
type conversion with the new precision and scale. A `Double` or `Float` column generated before Prefab mapped them to
`DOUBLE PRECISION` and `REAL` is converted by the next generated migration the same way:

```sql
ALTER TABLE "product"
ALTER COLUMN weight TYPE DOUBLE PRECISION USING CAST(weight AS DOUBLE PRECISION);
```

The cast keeps the stored values, but a `DECIMAL (19, 4)` that was rounded to four decimals stays rounded. Narrowing a
`DECIMAL` makes the database fail the migration when an existing value does not fit; fix or move those rows in a
manual migration first. See [Numeric types](built-in-types.md#numeric-types).

Example staged backfill: first add `normalizedName` as nullable and deploy its generated migration, then add
`src/main/resources/db/migration/V3__backfill_normalized_name.sql`:

```sql
UPDATE "product"
SET "normalized_name" = lower("name")
WHERE "normalized_name" IS NULL;
```

After the backfill has completed in the target environment, update the model to make the field non-null and provide
an appropriate `@DbDefaultValue` if required. Compile and review the next generated migration before deploying it.
Choose version numbers that fit the existing history; the example `V3` assumes `V2` is the preceding migration.

### Deployment, history, and recovery

Flyway records applied versions and checksums in its schema history table. At startup it validates the files against
that history and runs pending migrations; it does not make an unsafe schema change safe. Editing a migration that
has already run causes checksum validation to fail and can conceal a mismatch between the recorded history and the
database. Do not edit or replace an applied migration. Add a new, reviewed forward migration instead.

Review every generated file before release, especially `DROP COLUMN`, `DROP TABLE`, type casts, `SET NOT NULL`, and
index replacement. Confirm data preservation, lock/runtime impact, backfill order, and compatibility with versions
of the application that may be running concurrently. Prefab does not provide zero-downtime rollout orchestration,
automatic data backfills, or production schema recovery. If production migration validation fails, stop and assess
the live schema and Flyway history with the database operator; do not delete the production schema or use the test
reset behavior described below as a repair.

### Test-only checksum reset

`@IntegrationTest` imports a test Flyway strategy. When the reset is on, it checks the last applied migration; if its
checksum does not match, the strategy calls `Flyway.clean()` and then migrates again. The reset is on by default for
the PostgreSQL container that `prefab-test` starts (together with `spring.flyway.clean-disabled=false`), and off for
every other database. Set `prefab.flyway.auto-clean-on-mismatch` to `true` or `false` to decide yourself; an explicit
`true` also needs `spring.flyway.clean-disabled=false` outside a Prefab container. This is a destructive test
convenience for disposable test databases, not a production recovery procedure. Enable Flyway clean only for isolated
test environments and never set this up against production data. Where the reset is off, a checksum mismatch fails
normally and must be investigated. See [test defaults](configuration.md#test-defaults).

## MongoDB: generated rename scripts

With Spring Data MongoDB on the processor classpath, Prefab can generate JavaScript migration files under
`mongo/migration/V{n}__generated.js` in compiler output (normally `target/classes/mongo/migration/`). Unlike the
PostgreSQL path, it does not diff a relational schema. The Mongo generator recognizes `@DbRename` on a collection
type or a field, including nested fields, and emits collection/field renames:

```java
@Aggregate
@DbMigration
@DbRename("LegacyProduct")
public record Product(
        @Id Reference<Product> id,
        @DbRename("oldName") String name,
        Price price
) {
    public record Price(@DbRename("oldAmount") BigDecimal amount, String currency) {}
}
```

The generated operations have this form:

```javascript
db.getCollection("legacyProduct").renameCollection("product");
db.getCollection("product").updateMany({}, { $rename: { "oldName": "name" } });
db.getCollection("product").updateMany({}, { $rename: { "price.oldAmount": "price.amount" } });
```

The generator scans prior generated `V{n}__generated.js` files and avoids emitting rename operations it recognizes
there. This is not a MongoDB migration history or checksum system: Prefab does not run these scripts at startup,
track their application in MongoDB, or generate general-purpose scripts for field additions, removals, type changes,
defaults, indexes, or data backfills. Plan, version, review, execute, and record MongoDB migrations with the
application's chosen operational process. Do not assume Flyway's SQL execution or checksum behavior applies to
MongoDB.

MongoDB integration tests have a separate test helper that removes all documents before each test instance is prepared;
it keeps the collections, so the indexes created at startup survive.
That reset is test-only and is unrelated to generated MongoDB migration execution.

See also [Generated Artefacts: Database migrations](generated-artefacts.md#66-database-migration-scripts) and
[Troubleshooting](troubleshooting.md#generated-migration-script-conflicts-with-existing-schema).
