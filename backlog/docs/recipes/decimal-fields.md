# Exact amounts and big numbers

**Budget:** 750 tokens. **Verified example:** [Product price](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/catalog/Product.java) and its [validation test](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/catalog/ProductValidationIntegrationTest.java) and [round-trip test](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/catalog/ProductIntegrationTest.java) (`createProduct_givenPriceWithinThePrecision_isStoredExactly`).

Use `BigDecimal` for money and every exact amount, and `BigInteger` for whole numbers beyond `long`. Declare the limits once with `@Decimal(precision, scale)`; never use `double` or `float` for money.

**Rules**
- `precision` counts all digits, `scale` the digits after the decimal point: `@Decimal(precision = 12, scale = 2)` is up to 10 digits before the point and 2 after it. A `BigInteger` needs `scale = 0`.
- Put `@Decimal` on the aggregate field (it sets the column `DECIMAL (12, 2)` and the Avro `decimal` logical type of an event field) **and** on the `@Create` constructor and `@Update` method parameter (it makes the request reject a value with too many digits, with `400`, instead of rounding it).
- Without `@Decimal`: `BigDecimal` is `DECIMAL (19, 4)`, `BigInteger` is `DECIMAL (38, 0)`; the request applies the same limits.
- Changing the values generates an `ALTER COLUMN ... TYPE` migration; narrowing fails on rows that do not fit.
- `Double` is `DOUBLE PRECISION` and `Float` is `REAL`: approximate, no `@Decimal`. A column generated before as `DECIMAL (19, 4)` gets a conversion migration.
- `@Filter` range operators, JSON, mothers (`@Example("12.50")`) and Avro events work for both types.

**Test:** post a value with one digit too many and expect `400`; post one at the limit and read it back unchanged.

**Common mistake:** `@Decimal` only on the field. The request parameter is what is validated, so the default limits apply and a value too large for the column reaches the database.

Details: [`@Decimal`](../annotation-reference.md#decimal), [numeric types](../built-in-types.md#numeric-types).
