# Aggregate with REST CRUD

**Budget:** 750 tokens. **Verified example:** [Product aggregate](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/catalog/Product.java) and [CRUD integration test](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/catalog/ProductIntegrationTest.java).

Annotate the record with `@Aggregate`, then add `@Create`, `@GetById`, `@GetList`, `@Update` and `@Delete` only for the operations this resource needs. Put create behavior in an annotated constructor and state changes in annotated methods that return the new record.

Add `prefab-rest` alongside `prefab-core` and `prefab-annotation-processor`; REST generation is an opt-in frontend module.
Add `prefab-openapi` separately if the application should serve OpenAPI and Swagger UI.
Keep operation intent in `core.annotations.operation`; for a REST-only custom method or path, add
`@RestEndpoint(method = "POST", path = "/approve")` next to `@Update`. It configures the element's only operation and
the method defaults from it (`PUT` for `@Update`); name `operation = ...` only on an element with several operations.

**Rules**
- Use `@Id Reference<Product>` and `@Version long version`; keep the aggregate immutable.
- Put `@Create` on the constructor, never on the record type: a type-level `@Create` is a compile error on aggregates.
- Declare Jakarta validation on the aggregate field; parameters inherit it ([validation](validate-create-and-update-requests.md)).
- Put `@Doc` and `@Example` on operation parameters for REST OpenAPI descriptions and examples; shared request
  records retain those annotations rather than generated Swagger annotations.
- A generated delete of a missing aggregate throws `NotFoundException`; it is not silently idempotent.
- Run `mvn test` to compile the model, generate endpoints and test the generated client.

**Common mistake:** writing a controller, DTO, repository or migration by hand, or omitting `prefab-rest` and wondering why no HTTP route exists. Add the module and Prefab annotations to the aggregate instead; generated classes under `target/` are not source files.

Details: [REST CRUD reference](../feature-guides.md#71-rest-crud-operations), [generated artefacts](../generated-artefacts.md).
