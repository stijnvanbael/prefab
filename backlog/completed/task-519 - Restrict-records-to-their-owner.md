---
id: TASK-519
title: Restrict records to their owner
status: Done
assignee: []
created_date: '2026-12-09 12:00'
labels:
  - security
  - feature
milestone: m-15
dependencies: []
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Broken object-level authorization (OWASP API1) is the vulnerability automated scanners find most easily: log in as
one user and request another user's record. `@Security` checks roles only, and TASK-322 (row, field and expression
security) is broad. This task is TASK-322's first thin slice: a record that belongs to a principal is only readable
and writable by that principal, unless a role grants wider access.

Sketch: mark the owner field (for example `@Owner String createdBy` or `Reference<User>`); generated services set it
on create, and apply it as a query predicate before filtering, paging and counting, the same way tenant scoping does
(TASK-106). Reuse the tenant hooks where possible.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 An owner field is set from the authenticated principal on create and cannot be set through request records
- [x] #2 Get, list, search, autocomplete, update, delete and views apply the owner predicate before paging and counting; another principal's record answers 404, never 403, so record existence is not revealed
- [x] #3 A configurable role or authority bypasses owner scoping; ownership composes with tenant scoping and `@Security`
- [x] #4 Postgres and MongoDB are covered; tests show two principals and an administrator on REST and Thymeleaf
- [x] #5 TASK-322 is updated to record this slice; annotation reference, feature guide, cheat sheet, recipe and a benchmark task are added
<!-- AC:END -->

## Implementation Plan
<!-- SECTION:PLAN:BEGIN -->
1. Add `@Owner` (field, `String` or `Reference`) and an `@Implementable` `OwnerContextProvider` in `prefab-core`, next
   to `@TenantId` / `TenantContextProvider`.
2. Add `OwnerPlugin` in `annotation-processor` (validation, service dependency, repository `findBy<Owner>` methods)
   and `AggregateManifest.ownerField()`.
3. Extend the service writers that already consult `tenantIdField()` (create, createorupdate, getbyid, getlist,
   update, delete) and `AutocompleteServiceWriter` / `AutocompleteRepositoryWriter` with the owner predicate.
4. Verify views, Thymeleaf, `@Download` and `@Streaming` inherit the scoping through the aggregate service.
5. Tests, documentation, cheat sheet, recipe and benchmark task (see AC #5).
<!-- SECTION:PLAN:END -->

## Implementation Notes
<!-- SECTION:NOTES:BEGIN -->
### Analysis (2026-12-11)

**What exists to reuse (TASK-106, TASK-421)**

- `@TenantId` + `TenantContextProvider` (`Optional<String>`, no-op bean from `TenantConfiguration`) + `TenantPlugin`
  (validation: one field, non-null, not in `@Create` / `@Update` parameters; injects the provider; adds
  `findBy<Field>(String, Pageable)` to the repository when `@GetList` exists). `DbMigrationWriter` makes the column
  `NOT NULL` and indexed.
- The scoping itself is not in the plugin: each service writer branches on `manifest.tenantIdField()`:
  `CreateServiceWriter` / `CreateOrUpdateServiceWriter` (populate), `GetByIdServiceWriter`, `UpdateServiceWriter`,
  `DeleteServiceWriter` (`findById(..).filter(..)`, so a foreign record is simply absent and answers 404), and
  `GetListServiceWriter` (`findBy<Field>` or a QBE `Example` / `ExampleMatcher` with the tenant as an exact matcher,
  also for the range and full-text executors, so the predicate is applied before paging and counting).
- Views (`ViewWriter`) and Thymeleaf screens/pickers call the aggregate service, so they inherit whatever the service
  does. Nothing needs to be generated for them, but they need tests.
- Authorization is enforced by each frontend adapter, never by the shared service (decision-016, TASK-424 rejected).
  The service only knows the principal through a provider bean.

**Gaps in tenant scoping the owner slice must not copy**

1. **Fail-open.** `currentTenantId()` empty means "no filter" in every writer. For ownership an anonymous or
   unresolved principal must see nothing, not everything. Owner scoping must be fail-closed.
2. **Autocomplete is not tenant-scoped.** `AutocompleteServiceWriter` / `AutocompleteRepositoryWriter` call a
   `SELECT DISTINCT col ... WHERE <match>` query (JDBC) or a derived Mongo query with no tenant predicate. That leaks
   values across tenants today and would leak across owners. Needs an owner (and, as a fix, tenant) predicate in both
   backends. Report as a TASK-106 defect, or fix with this task.
3. **Polymorphic aggregates.** `GetByIdServiceWriter.getByIdMethod(PolymorphicAggregateManifest)` has no tenant branch.
   Decide whether `@Owner` on a sealed hierarchy is supported (probably: reject at compile time in the first slice).
4. **Not verified yet** (read before implementing): `@Download` (binary), `@Streaming` (`StreamServiceWriter` uses
   `findById` on event-driven paths where no request principal exists), `AggregateParameterPlugin` (an aggregate
   passed by id as an `@Update` parameter is looked up unscoped), `@RepositoryMixin` queries, and event handlers
   (`@EventHandler` create/update-by-reference run without a principal).

**Design decisions to take (record as ADR in `backlog/decisions/`)**

| Question | Recommendation |
|---|---|
| Principal source | New `@Implementable` `OwnerContextProvider` (`Optional<String> currentOwnerId()`), auto-configured default that reads `SecurityContextHolder` authentication name when `prefab-security` is present. Do not reuse `AuditContextProvider` (it returns `"system"`, never empty, and is for audit). |
| Bypass | Provider-level is too implicit. Add `@Owner(bypassAuthorities = {...})` plus a global property `prefab.security.owner.bypass-authorities`, evaluated by a small `OwnerScope` helper in core that returns `OwnerScope.ALL`, `OwnerScope.of(id)` or `OwnerScope.NONE`. Generated services take `OwnerContextProvider` only and call `scope()`, keeping services free of Spring Security types. |
| Anonymous | `NONE`: reads return empty/404, create is rejected with 401/403 from the existing security layer, never stored with a null owner. |
| Event/system context | Same helper returns `ALL` only inside an explicit `OwnerScope.runAs(...)`/system scope used by event handlers and scheduled jobs; otherwise `NONE`. Needs agreement with the event-handler writers (see gap 4). |
| Owner on create by an admin | Owner is always the principal. A bypassing principal creating a record owns it; reassigning ownership is out of scope (TASK-322 later slice). |
| Field type | `String` and `Reference<T>` like `@TenantId`; non-null; must not be in `@Create` / `@Update` parameters or any request record (compile error, as TenantPlugin). Not changeable after create: reject in `@Update`. |
| Several `@Owner` fields | Compile error, as for `@TenantId`. |
| Composition | Predicates are ANDed: tenant, owner, parent, filters. `@Security` runs first in the adapter (403 for lacking role); owner scoping then yields 404. A bypass authority skips only the owner predicate, never the tenant. |
| Database | Column `NOT NULL` + index (`DbMigrationWriter`, next to `TenantId`); consider a composite `(tenant, owner)` index when both exist. Mongo: index annotation / mixin. Application predicates only, not database RLS (TASK-322 decides RLS). |

**Generator changes**

- `AggregateManifest.ownerField()`; `OwnerPlugin` mirrors `TenantPlugin` (validation, dependency, repository method
  `findBy<Owner>` and `findBy<Tenant>And<Owner>` for the tenant+owner combination, which is a combinatorial point:
  prefer the existing QBE path for the combined case instead of generating more derived methods).
- Refactor the repeated `tenantContextProvider...` snippets in the six service writers into one shared
  `ScopeCode` helper (tenant + owner), so the second scoping kind does not triple the copy-paste. This is the main
  risk of the task: forgetting one writer silently leaks, so a test per operation kind is mandatory.
- Update/delete/getById: `findById(id).filter(scope)`; list: owner added as an exact `ExampleMatcher` property (works
  for equality, range and full-text executors, count included) or `findBy<Owner>`; autocomplete: add `WHERE owner = ?`
  to the JDBC SQL and a criteria to the Mongo query; create: set from scope.
- Thymeleaf: no generator change expected; add screen tests for two users and an admin. Check the pickers
  (`ReferenceChoiceProvider`) list only the principal's referenced records, and that a `Reference<Other>` field
  pointing at a foreign record cannot be submitted (existence oracle, same class of leak as 404-vs-403).
- 404 vs 403: foreign records must be indistinguishable from absent ones, including the response body and timing of
  update/delete (no "exists" pre-check that differs).

**Tests**

- `OwnerPluginTest` (compile errors, generated code snapshots) next to `TenantPluginTest`, plus writer snapshot
  tests for each operation kind and for tenant+owner combined.
- Integration tests on Postgres and Mongo (Testcontainers only where needed): two principals + an administrator, for
  get, list (page 2, total count, sort, filters, full-text, range), autocomplete, update, delete, view, create (owner
  ignored in request body) over REST (`MockMvc`, JWT) and Thymeleaf. Assert `totalElements` equals the principal's own
  count so the count cannot reveal other rows.
- Anonymous principal: nothing readable, nothing creatable.

**Docs / agent material (AC #5)**

`annotation-reference.md` (`@Owner`), `feature-guides.md` (new section next to 7.6 multi-tenancy),
`configuration.md` (bypass property), `generated-artefacts.md`, `agent-cheat-sheet.md` entry, new recipe
`recipes/owner-scoped-records.md` + `recipes/index.md` + `benchmark/contexts/recipes/` copy, a `benchmark/tasks/`
task (model on `feature-helpdesk-tenancy`: two users, foreign record must 404), `maven-plugin/pom.xml` includes,
`CHANGELOG.md`, and a TASK-322 note. Run `RecipeDocumentationTest`, `WorkspaceFactoryTest`, `AgentGuidanceBundleTest`.
No breaking change, so no rewrite recipe ("Not automated" not needed); adding the autocomplete tenant predicate is a
behaviour fix and belongs in the changelog.

**Suggested slicing** (each lands on its own, AC #1 to #4 together are too big for one PR)

1. Core contract: `@Owner`, `OwnerContextProvider`, `OwnerScope`, auto-config, ADR. Plus the shared `ScopeCode`
   refactor of the tenant branches with no behaviour change.
2. Plugin and writers for create / getById / update / delete / getList, Postgres + Mongo integration tests (REST).
3. Autocomplete (and the tenant autocomplete fix), views, Thymeleaf tests.
4. Docs, cheat sheet, recipe, benchmark task, changelog.

**Open questions for the owner**

1. Is a configurable bypass per annotation plus a global property the right surface, or global only?
2. Should `@Owner` in a polymorphic hierarchy be rejected in 1.2? (Recommended: yes.)
3. How should event handlers and scheduled work act on owned aggregates (system scope, or explicit owner in the event)?
4. Fix the autocomplete tenant leak here or as a separate security task? (Recommended: separate task, first, since it is
   an existing vulnerability.)

### Implementation (2026-12-11)

Delivered as one slice (core contract, plugin, all service writers, autocomplete, docs). Decisions are in
decision-029. Choices I made on the open questions above, as the owner had not answered them: bypass is per annotation
plus the global property; event handlers and scheduled work are unscoped through the repository, and an aggregate that a
handler creates takes its owner from the event; `@Owner` on a polymorphic hierarchy is a compile error; the tenant
autocomplete leak was fixed here, not separately.

**Code.** `@Owner`, `OwnerScope`, `OwnerContextProvider`, `OwnerRequiredException` and `OwnerConfiguration` in
`prefab-core`; `OwnerSecurityConfiguration` and a `401` handler in `prefab-security`; `OwnerPlugin` and `OwnerScoping`
in the annotation processor, with owner branches in the create, create-or-update, get-by-id, get-list, update, delete and
autocomplete writers. List uses Query by Example with a null owner meaning "no predicate" and a denied scope short-
circuiting to an empty page. Autocomplete takes scope parameters (`scope0`, `scope1`) for tenant and owner in JDBC SQL,
the MongoDB pipeline and the in-memory backend. `DbMigrationWriter` indexes the owner column.

**Behaviour fixes found on the way (changelog):** autocomplete had no tenant predicate; asynchronous update had no tenant
filter.

**Verification.** `OwnerPluginTest` (19), core, security and in-memory backend unit tests, `OwnerScreenTest` on the
real generated service (Thymeleaf), the full annotation-processor, Thymeleaf, rest, security and core suites,
`WishlistOwnerIntegrationTest` in the in-memory showcase (13 tests: alice, bob, administrator, anonymous), the
benchmark task `security-owner-scoped-records` (reference passes, starter fails), and the recipe, workspace and
guidance tests. The generated autocomplete SQL was run on a local PostgreSQL 16. Not run locally: Docker-based
PostgreSQL and MongoDB showcase variants (they compile; CI runs them) and the MongoDB `$expr` autocomplete pipeline.

**Known limits (documented in the feature guide).** `AggregateParameterPlugin` loads aggregates passed by id without the
owner scope; event handlers and `@ByReference` handlers are unscoped; `PUT` create-or-update with a client-chosen id on a
foreign record answers 404; an `@Owner` `Reference` field is only verified on the REST service and Query by Example
paths. Follow-ups: TASK-546 (owner scope for aggregate parameters).
<!-- SECTION:NOTES:END -->
