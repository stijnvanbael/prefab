# Validate create and update requests

**Budget:** 750 tokens. **Verified example:** [Product aggregate](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/catalog/Product.java) and its [validation test](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/catalog/ProductValidationIntegrationTest.java).

Declare each rule once, on the aggregate field. The `@Create` constructor and `@Update` method parameters that map to a field inherit its Jakarta constraints and `@Decimal`, and the generated request rejects a violation with `400 Bad Request`.

**Rules**
- A parameter inherits when it has the same name and type as a field and declares **no** constraint of its own.
- A parameter that declares any constraint keeps exactly that, nothing is merged. Use it for a deliberate difference, such as an unbounded `@Text` field with `@Size(max = 2000)` on the parameter.
- A `@Nullable` parameter does not inherit `@NotNull`, `@NotBlank` or `@NotEmpty`.
- A parameter without a matching field (a different name or type) validates only what it declares.
- The processor prints a `NOTE` per inherited constraint. `-Aprefab.validation.inheritFieldConstraints=false` turns the inheritance off.
- A constraint on the field alone is not applied to the aggregate when you construct it in code.

**Test:** send a blank name or a negative price to the create and to the update endpoint and expect `400`; assert the stored record is unchanged.

**Common mistake:** repeating `@NotBlank @Size(max = 255)` on every parameter, or adding one unrelated constraint to a parameter and expecting it to still inherit the others.

Details: [inherited field constraints](../annotation-reference.md#inherited-field-constraints), [`@Decimal`](../annotation-reference.md#decimal).
