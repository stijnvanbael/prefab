# Keep a field out of responses

**Budget:** 750 tokens. **Verified example:** [Customer internal note](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/customer/Customer.java) and its [integration test](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/customer/CustomerInternalNoteIntegrationTest.java).

Put `@Omit` on an aggregate field that is stored and used by domain logic but must never reach a client, such as a password hash or an internal score. Do not write a second record or a `@ViewOf` view without the field.

**Rules**
- The field stays in the table and in events that declare it; it disappears from every generated response, OpenAPI schema, test client and response assertion, in every frontend.
- A `@Create` or `@Update` parameter named like the omitted field is a compile error. Give the parameter another name (`password` for `passwordHash`) and derive the field, or use `@Omit(writeOnly = true)` when clients may supply it.
- `@Filter`, `@Autocomplete`, `@Id`, a default `@GetList` sort and a `@ViewOf` component on an omitted field are compile errors; a request that sorts by it gets `400`.
- Only aggregate fields qualify, not components of value objects or events.

**Test:** read the stored value through the generated `{Aggregate}Repository` and check the response record has no such component.

**Common mistake:** `@Transient`. That keeps the field out of the database and still returns it.

Details: [`@Omit`](../annotation-reference.md#omit).
