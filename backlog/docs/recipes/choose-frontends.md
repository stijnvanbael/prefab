# Choose which frontends expose an operation

**Budget:** 750 tokens. **Verified example:** [Invoice](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/invoicing/Invoice.java) and the selection rules exercised by [FrontendContractTest](../../../annotation-processor/src/test/java/be/appify/prefab/processor/FrontendContractTest.java).

A frontend generates adapters for the operations it exposes. Add `prefab-rest` to the application and processor classpaths for HTTP. REST exposes every public operation by default. Without it, Prefab generates shared services but no HTTP controllers or REST runtime.

**Steps**
1. Add `prefab-rest` when the application needs HTTP endpoints. List frontends on the aggregate with `@Aggregate(frontends = Frontend.REST)`, or on a single operation with `frontends = {Frontend.REST, Frontend.MCP}` on `@Create`, `@Update`, `@Delete`, `@GetById`, `@GetList`, `@Download`, `@Streaming` or `@Autocomplete`.
2. Use `Frontend` constants (`REST`, `MCP`, `GRAPHQL`, `THYMELEAF`); third-party frontends use their own id.
3. Recompile and read `target/prefab/agent-context.md`: *Operations* shows which frontends expose each operation, and each frontend has its own section.

**Rules**
- An operation's own `frontends` replaces the aggregate's list; it does not add to it.
- With the matching module present and nothing declared, REST, GraphQL and Thymeleaf expose every public operation; MCP exposes only operations that select it.
- `Exposure.INTERNAL` always wins: the operation keeps its service method but no frontend exposes it.
- Polymorphic subtype operations inherit the root's exposure and frontend selection. A REST request for a hidden variant is rejected even when it shares a route with exposed variants.
- To share a polymorphic create request, put the same `@RequestGroup("create")` on its variant constructors; use the same group on same-named `@Update` methods for an update union. Routes do not create groups. See [Promotion](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/catalog/Promotion.java).
- Add `@ServiceKey` to a string parameter that must be separate from the shared request. REST reads it from a matching URL placeholder or otherwise from the body. Route placeholders alone do not change shared service inputs; clients bind them in route order.
- An id that no frontend module declares is a compile error naming the module to add. Add the module instead of removing the id.
- `-Aprefab.frontend.<id>.default=all|explicit` changes what a frontend exposes when nothing is declared.

**Test:** an operation that REST does not expose answers `404`/`405` over HTTP, while the generated `{Aggregate}Service` method still works.

**Common mistake:** using `frontends` to hide an operation from every client. Use `exposure = Exposure.INTERNAL`.

Details: [Frontend selection](../annotation-reference.md#frontend-selection).
