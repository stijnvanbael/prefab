# TASK-411 frontend contract prototype

This standalone, non-reactor prototype backs [decision-016](../../decisions/decision-016%20-%20Frontend-extension-contract.md).
It generates two frontends from the same aggregate in one compilation:

- **REST**, by the unchanged Prefab annotation processor;
- **tools**, a minimal second frontend (`ToolsFrontendPlugin`), shaped like the MCP tools of TASK-127 but without a
  protocol dependency. It generates `<Aggregate>Tools` in `infrastructure.tools`, one public method per selected
  operation, each delegating to the generated `<Aggregate>Service`.

The tools frontend only uses the proposed contract:

- `AggregateOperations` derives a frontend-neutral, sealed `AggregateOperation` model (create, get by id, list,
  update, delete) with an `Access` rule from `@Security`, the resolved `Exposure` and the declared frontends. It
  carries no HTTP method or path.
- `FrontendSelection` decides whether a frontend exposes an operation: `INTERNAL` exposes nothing, an operation's
  selection replaces the aggregate's, and without a selection the frontend's default policy applies (`ALL_PUBLIC`
  for REST, `EXPLICIT` for the tools/MCP frontend).
- `@Frontends` stands in for the proposed `frontends` attribute on `@Aggregate` and the operation annotations.

`FrontendContractPrototypeTest` compiles `Todo` (selected for `rest` and `tools`, one command restricted to `rest`,
one `INTERNAL`) and `Tag` (no selection). The generated tools compile against the generated service, both frontends
render the same `@PreAuthorize` rules from one `@Security`, and the test pins the gaps that the decision assigns to
follow-up tasks: the service itself enforces neither authorization nor validation, and the list default sort of the
`Pageable` overload comes from the REST controller.

Generated `TodoTools`, abridged:

```java
@Component
public class TodoTools {
    private final TodoService service;

    @PreAuthorize("hasAuthority('ROLE_PLANNER')")
    public String createTodo(CreateTodoRequest request) {
        return service.create(request);
    }

    @PreAuthorize("hasRole('READER')")
    public Optional<Todo> getTodo(String id) {
        return service.getById(id);
    }

    @PreAuthorize("isAuthenticated()")
    public Page<Todo> listTodos(TodoQuery query) {
        return service.getList(query);
    }

    @PreAuthorize("isAuthenticated()")
    public Optional<Todo> completeTodo(String id) {
        return service.complete(id);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public void deleteTodo(String id) {
        service.delete(id);
    }
}
```

Run from the repository root after installing the processor (`mvn install -pl annotation-processor -am -DskipTests`):

```shell
mvn -f backlog/prototypes/task-411/pom.xml test
```

This is deliberately not registered in the root Maven reactor and is not a production module or a proposed public
API. Out of scope: parents, path variables, binary parts, views, streaming and polymorphic aggregates, which the
full operation model in decision-016 covers. The tools return the aggregate itself for brevity; a real frontend must
build its output from `ClassManifest.responseFields()` so that `@Omit` fields never leave the server (decision-018 on
response field omission).

## Security check

The prototype was checked against the MCP security model of
[decision-031](../../decisions/decision-031%20-%20Security-model-of-the-MCP-frontend.md) (TASK-522). Gaps, all for
TASK-127: an aggregate-level selection exposes writes, `@Security(enabled = false)` and a missing `prefab-security`
produce anonymous tools, there are no destructive annotations, results are the aggregate itself instead of
`responseFields()`, service exceptions propagate unmapped, and there is no rate limiting or audit. The full table is in
the decision. The prototype is intentionally not changed: it backs decision-016.
