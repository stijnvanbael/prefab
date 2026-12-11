---
id: decision-031
title: Security model of the MCP frontend
date: '2026-12-11'
status: accepted
related_tasks:
  - TASK-522
  - TASK-127
  - TASK-411
  - TASK-519
  - TASK-520
  - TASK-525
  - TASK-523
  - TASK-425
  - TASK-429
---

## Context

TASK-127 exposes aggregate operations as MCP tools. An agent that calls them reads stored data, and stored data is
written by other people: a title, a comment or an imported description can contain text that tells the agent of
another user to call a destructive tool or to read records and repeat them somewhere. This is indirect prompt
injection. No formatting of a result makes a model ignore text it has read, so Prefab cannot prevent the injection. It
can bound what an injected instruction can do, and make every call attributable.

That gives the MCP frontend three properties that REST does not have: the caller is software that acts on a user's
behalf and can be steered by data; it calls faster than a person and loops; and its tool list is a deliberate
choice, because every tool is offered to a model (decision-016: policy `EXPLICIT`). The shared rules stay as they are:
authorization is enforced by each frontend adapter (decision-016 amendment), the service scopes data by owner and
tenant (decision-029), limits live in the service and a `RateLimiter` SPI (decision-030), and `@Omit` fields leave
through no frontend (decision-018). This decision applies them to MCP and adds what MCP needs on top.

The MCP specification (2025-06-18 and later) treats an MCP server over HTTP as an OAuth 2.1 resource server, defines
`structuredContent` with an `outputSchema`, tool annotations (`readOnlyHint`, `destructiveHint`, `idempotentHint`,
`openWorldHint`) that clients may use to ask for confirmation, and requires `Origin` validation for the HTTP transport.
Annotations are hints from the server; a client may ignore them, so nothing below relies on them for enforcement.

## Decision

### 1. Exposure: read-only by default

- Frontend `mcp` keeps the policy `EXPLICIT` of decision-016: nothing is a tool until it selects `Frontend.MCP`.
- **Read operations** (`@GetById`, `@GetList`) become tools when the aggregate, or the operation, selects the frontend.
- **Mutating operations** (`@Create`, `@Update` including commands, `@Delete`) become tools **only when the operation
  itself selects the frontend**. A selection on the aggregate, and `-Aprefab.frontend.mcp.default=all`, never expose
  one. This is an exception to the inheritance rule of decision-016 that applies to the MCP frontend only; REST keeps
  it. The operation model carries a `mutating` trait (derived from the operation kind) so a frontend does not guess.
- Per operation, never per aggregate: an agent that needs to read an aggregate does not get to delete it because a
  developer wrote one annotation.
- **One record per call.** No generated tool deletes or updates more than one aggregate, and none takes a filter to act
  on. An injected "delete everything" costs one rate-limited call per record.
- **Kinds without a reviewed mapping are not exposed**: `@Download`, `@Streaming`, `@Autocomplete`, forms and view
  commands. Selected on the aggregate they are skipped; selected on the operation itself they are a compile error
  that says the kind is not supported by `prefab-mcp`. Views (`@ViewOf` queries) follow the read rule once TASK-127
  maps them. MCP resources, if offered for read operations, follow every rule here, and `resources/list` never
  enumerates records.
- **Anonymous operations are never tools.** `@Security(enabled = false)` on an operation that selects MCP is a compile
  error, because a tool acts as an end user (section 2).
- `prefab-mcp` depends on `prefab-security`. Without it the tools would be anonymous, so the module does not start
  that way and has no switch for it.

### 2. Identity: the tool acts as the end user

- The only supported transport is **Streamable HTTP with a bearer token** from the caller. A stdio server has no end
  user and is not generated or supported.
- The MCP endpoint is an OAuth 2.0 resource server on the application's `prefab-security` setup: the token is
  validated, including its **audience**, which must name this application (the check of TASK-517), and it is **never
  forwarded** to another service. Protected resource metadata is published as the specification requires.
- **Identity is taken from each HTTP request**, never from an MCP session. A session id is not a credential and
  caches no identity, so a revoked or expired token stops working on the next call.
- The tool handler calls the generated service **in the caller's security context** (the same `SecurityContext`
  `OwnerContextProvider` and `TenantContextProvider` read). There is no shared service account, no static API key, no
  `runAs`, and no tool that takes a user id as an argument. The generated tool checks the operation's `@Security`
  rule (`@PreAuthorize`, decision-016), the service applies tenant and owner scope (decision-029), so a record of
  another principal answers *not found*, indistinguishable from an absent id.
  The context must reach the thread that runs the service; TASK-127 tests that with two principals.
- **A token needs the scope `mcp`** (authority `SCOPE_mcp`, `prefab.mcp.required-authority`; blank disables the check
  and logs a startup warning). A token minted for the web UI cannot call the agent endpoint, and the consent screen of
  the identity provider is where a user narrows what an agent may do.
- **Residual risk, stated:** an agent can do everything its user's token can do inside the exposed tools. That includes
  an owner-bypass authority such as `ROLE_ADMIN` (decision-029). The recommendation, put in the feature guide and the
  recipe, is to issue agent tokens without bypass authorities. A rule that withholds the bypass from MCP callers is a
  possible follow-up and is not part of this decision.
- Requests with an `Origin` header outside `prefab.mcp.allowed-origins` (default: empty, so every browser origin is
  refused) answer `403`, as the specification requires against DNS rebinding. Clients that are not browsers send no
  `Origin`. CORS for browsers is TASK-523's subject.
- The request body limit of decision-030 (`prefab.request.max-body-size`) applies to the MCP endpoint.

### 3. Destructive tools are marked

Every tool sets all four annotations explicitly and never relies on the specification's defaults:

| Operation | `readOnlyHint` | `destructiveHint` | `idempotentHint` | `openWorldHint` |
|---|---|---|---|---|
| get by id, list | `true` | `false` | `true` | `false` |
| create | `false` | `false` | `false` | `false` |
| update, command | `false` | **`true`** | `false` | `false` |
| delete | `false` | **`true`** | `true` | `false` |

- An update overwrites existing state, so it is destructive by this table. There is no attribute that lowers the
  marking in the first slice: a wrong `false` removes a confirmation the user needed, a wrong `true` costs one click.
- `openWorldHint` is `false` everywhere because Prefab generates no tool that fetches a URL, sends a message or reaches
  anything outside the application. A tool that did would join private data, untrusted text and an exfiltration
  channel, which is the combination to avoid.
- The tool `title` comes from `@Doc`. The annotations are hints for the client; the enforcement is sections 1, 2 and 5.
- **No confirmation argument.** A `confirm=true` parameter would be filled in by the same agent an injection
  steers, so it protects nothing.

### 4. Results are data

- Tools return `structuredContent` with an `outputSchema`, built from `ClassManifest.responseFields()`, so **`@Omit`
  fields never appear**, in the schema or in a result (decision-018). The text content block is the JSON
  serialization of that same structure, for clients that ignore structured content, and nothing else.
- Prefab **never writes prose around stored values**: no "Found todo 'Buy milk'", no message template that embeds a
  field. A stored string appears only as a value in the structure, where a client can treat it as data.
- **Tool errors carry a fixed message from the service error vocabulary** (decision-016, TASK-429): `not found`,
  `conflict`, `invalid request` with property paths and the violated rule, `access denied`, `rate limited`. They never
  contain a stored or submitted value, a stack trace or an exception message from a lower layer. Authorization
  failures and foreign records are reported exactly as an absent record, as in decision-029.
- **Tool names, descriptions and schemas come from source code** (`@Doc`, `@Example`), never from stored data, and the
  tool list does not change with the data.
- **Results are bounded.** A list tool uses the page-size cap of TASK-427 with a lower default page size, and a result
  over `prefab.mcp.max-result-bytes` (default 256 KiB) is a tool error asking the caller to narrow the query rather
  than a truncated record. A bounded result limits how much injected text one call can bring in and how much one
  call can hand over.
- Input schemas contain no owner, tenant or audit field (decision-029, TASK-106), set `additionalProperties: false`,
  and arguments are validated by the service (TASK-425) and `InputLimits` (decision-030) like any other frontend.

### 5. Rate limits and audit

- **Every `tools/call` and `resources/read` is counted** on the `RateLimiter` SPI of decision-030, so an application's
  replacement limiter also covers MCP. The key is `mcp:user:<principal name>`, a different budget from REST, so an agent
  loop cannot lock its user out of the web UI.
- **Mutating calls have a second, stricter budget** (key `mcp-write:user:<principal name>`). The defaults are in
  `prefab.mcp.rate-limit.*` and are meant for an agent, not for a person.
- Unlike the REST limiter (opt-in in 1.x, decision-030), **MCP limiting is on by default**: `prefab-mcp` is a new
  module, so no running application can break, and an agent calls faster than a person. A rejection is a tool error
  with a fixed message and the retry delay, which an agent can act on; clients handle an HTTP `429` poorly.
  The SPI today has one capacity, so how the stricter budget is realised is a design question for TASK-127 under the
  constraint that the SPI stays compatible.
- **Every tool call is logged as a security event** with TASK-525's mechanism and TASK-507's logging context: tool,
  aggregate, operation, kind (`read`, `create`, `update`, `delete`), outcome (`ok`, `not-found`, `denied`,
  `invalid`, `rate-limited`, `error`), the pseudonymous principal, the OAuth client id from the token (`azp` or
  `client_id`) so an agent call can be told from a person's, and the JSON-RPC request id. Mutating calls log at
  `INFO` and reads at `DEBUG`; counters cover both (`prefab.security.events` by event type and operation, TASK-525).
- **Arguments and results are never logged.** They hold stored text, which may be personal data or an injected
  instruction, and the client name from `initialize` is self-declared, so it is logged only after truncation and
  control-character removal, or not at all.
- The feature guide shows an example alert: a principal with many `not-found` or `denied` outcomes, or any
  `rate-limited` outcome on the write budget, is the pattern of an agent that was steered.

## Check of the TASK-411 tools prototype

`backlog/prototypes/task-411` generates `<Aggregate>Tools` from the operation model. It is a sound starting point and
matches the model where it says so below; the gaps are inputs for TASK-127, and none is a defect of the prototype,
which was written for decision-016 before this model existed.

| Requirement | Prototype | Gap for TASK-127 |
|---|---|---|
| Policy `EXPLICIT`, `INTERNAL` always wins, operation selection replaces the aggregate's | Matches (`FrontendSelection`) | None |
| Read-only default: writes only when the operation selects MCP | Does not match: an aggregate-level selection exposes create, update and delete (`Todo` gets `createTodo`, `completeTodo`, `deleteTodo` from `@Frontends` on the type) | Add the `mutating` trait and the MCP inheritance rule; a test that a selection on the aggregate exposes only reads |
| One record per call | Matches: every method takes one id or one request, list is a read | None |
| `@Security` enforced at the adapter | Matches: `@PreAuthorize` from `Access`, the same rules as REST | None |
| Anonymous operations are not tools | Does not match: `@Security(enabled = false)` renders `permitAll()`, and without `prefab-security` (`ControllerUtil.SECURITY_INCLUDED` false) no `@PreAuthorize` is written at all | Compile error for `enabled = false`; require `prefab-security` |
| Acts as the end user, owner and tenant scoping apply | Not shown: the tools call the service, which now scopes by owner (decision-029), but no test has an `@Owner` or tenant aggregate or two principals | Test with two principals and an administrator over an MCP client; verify the context reaches the service thread |
| Destructive tools marked | Does not match: no annotations at all | Emit the table of section 3 for every tool |
| Results from `responseFields()`, never `@Omit` | Does not match: methods return `Optional<Todo>` and `Page<Todo>`, the aggregate itself (the README already says so) | Build output types and `outputSchema` from `responseFields()`; test with an `@Omit` field |
| Errors without stored values | Does not match: exceptions of the service propagate, and `delete` returns nothing for an absent id | Map the service error vocabulary to fixed tool errors; foreign and absent records identical |
| Bounded results | Partly: the service applies the `prefab.list.max-page-size` cap (TASK-427), but `listTodos` has no lower MCP default and no byte limit | Default page size and `prefab.mcp.max-result-bytes` |
| Rate limits | Does not match: none | Per-call and write budgets over `RateLimiter` |
| Audit events | Does not match: none | Event per call over TASK-525 |
| Kinds without mapping are not exposed | Matches: only create, get, list, update, delete exist | Compile error when an unsupported kind selects MCP |
| Transport, token validation, `Origin`, scope | Out of scope: the prototype has no protocol | Specified in section 2 |

## Options considered

| Option | Verdict |
|---|---|
| Expose the aggregate's writes with the aggregate's selection, as REST does | Rejected: an agent steered by injected text then holds delete rights nobody chose for it |
| A service account for MCP with its own roles | Rejected: breaks owner and tenant scoping and makes every call anonymous to the audit trail |
| A `confirm` argument or a server-side confirmation round trip | Rejected: the agent fills in the argument itself; real confirmation belongs to the client, which the annotations let it request |
| Sanitising or escaping stored text in results | Rejected: it cannot make a model ignore what it understands, and it changes the data. Prefab limits the damage instead |
| Truncating long values | Rejected: an agent would then act on a partial record. A result that is too large is an error |
| Reusing the REST rate limit budget | Rejected: an agent loop would lock its user out of the web UI, and one limit cannot suit both |
| stdio transport | Rejected: no end user and no token, so no owner scope |
| Removing the owner bypass for MCP callers now | Deferred: it needs the frontend in the owner scope of decision-029; token scopes and the recommendation come first |

## Consequences

- TASK-127's acceptance criteria and description carry these decisions; TASK-525 lists the MCP events; the operation
  model of decision-016 gains a `mutating` trait.
- Decision-016's default policy for MCP gains one rule: aggregate-level selection reaches read operations only.
- An agent cannot be given a write tool by accident. A developer who wants one writes the selection on that operation,
  where a reviewer sees it.
- A conforming client asks the user before an update or delete; a client that ignores the hints still meets the
  rate limits, the scoping and the audit trail.
- Prompt injection stays possible and its effect is bounded by what the user's token and the selected tools allow.
  The documentation says that plainly and does not call the frontend injection-proof.
- Applications that use an identity provider without scopes set `prefab.mcp.required-authority` to blank (or to an
  authority their provider issues) and accept the warning.
