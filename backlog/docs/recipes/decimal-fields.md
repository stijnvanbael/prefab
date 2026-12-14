# Exact amounts and big numbers

**Budget:** 750 tokens. **Verified example:** [Product price](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/catalog/Product.java) and its [validation test](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/catalog/ProductValidationIntegrationTest.java) and [round-trip test](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/catalog/ProductIntegrationTest.java) (`createProduct_givenPriceWithinThePrecision_isStoredExactly`).

Use `BigDecimal` for money and every exact amount, and `BigInteger` for whole numbers beyond `long`. Declare the limits once with `@Decimal(precision, scale)`; never use `double` or `float` for money.

**Rules**
- `precision` counts all digits, `scale` the digits after the decimal point: `@Decimal(precision = 12, scale = 2)` is up to 10 digits before the point and 2 after it. A `BigInteger` needs `scale = 0`.
- Put `@Decimal` on the aggregate field only: it sets the column `DECIMAL (12, 2)` and the Avro `decimal` logical type, and a `@Create` / `@Update` parameter of the same name and type without constraints inherits it, so the request rejects a value with too many digits with `400`.
- A parameter that declares any constraint of its own (`@Positive`, ...) keeps only that: repeat `@Decimal` on it.
- Without `@Decimal`: `BigDecimal` is `DECIMAL (19, 4)`, `BigInteger` is `DECIMAL (38, 0)`; the request applies the same limits.
- Changing the values generates an `ALTER COLUMN ... TYPE` migration; narrowing fails on rows that do not fit.
- `Double` is `DOUBLE PRECISION` and `Float` is `REAL`: approximate, no `@Decimal`. A column generated before as `DECIMAL (19, 4)` gets a conversion migration.
- `@Filter` range operators, JSON, mothers (`@Example("12.50")`) and Avro events work for both types.

**Test:** post a value with one digit too many and expect `400`; post one at the limit and read it back unchanged.

**Common mistake:** a parameter with its own constraint (`@Positive`) but without `@Decimal`: it no longer inherits the field's, so the default limits apply and a value too large for the column reaches the database.

Details: [`@Decimal`](../annotation-reference.md#decimal), [numeric types](../built-in-types.md#numeric-types).
