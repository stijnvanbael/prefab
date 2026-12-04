The application has `prefab-rest` on its dependency and annotation processor paths. Support tickets
(`com.example.support.Ticket`) are an HTTP API: `POST /tickets`, `GET /tickets/{id}` and
`DELETE /tickets/{id}` already exist.

- Declare in the model that `Ticket` is exposed through the REST frontend, using Prefab's frontend selection (not a
  hand-written controller or configuration).
- Add an `escalate` operation that sets the ticket's `priority` to `URGENT`. It must **not** be reachable over HTTP, but
  other code must be able to call it through the generated `TicketService` (method `escalate(String id)`).
- Add a `TicketImport` aggregate with an explicit `@CreateOrUpdate` pair and a REST route on its create operation;
  its named update selects only MCP. Keep the shared upsert service operation, but do not generate the combined HTTP
  endpoint unless both operations select REST.
