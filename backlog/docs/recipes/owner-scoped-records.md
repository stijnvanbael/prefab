# Owner-scoped records

**Budget:** 750 tokens. **Verified example:** [`@Owner` model](../../../annotation-processor/src/test/resources/owner/note/source/Note.java), [showcase `WishlistItem`](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/customer/WishlistItem.java) with its [integration test](../../../examples/showcase/src/test/java/be/appify/prefab/example/showcase/customer/WishlistOwnerIntegrationTest.java) and [processor tests](../../../annotation-processor/src/test/java/be/appify/prefab/processor/owner/OwnerPluginTest.java).

Use it when each user may only see their own records. Add one non-null `@Owner` `String` component (or `Reference`) that holds the owner. With `prefab-security` the owner is the name of the authenticated user; generated services stamp it on create and scope get, list, update, delete and autocomplete to it. Let administrators through with `@Owner(bypassAuthorities = "ROLE_ADMIN") String createdBy`.

**Rules**
- The owner never appears in a `@Create` constructor or an `@Update` method; clients cannot choose it. Keep it in the record, copy it in `@Update` methods.
- Another user's record answers `404`, not `403`; a list only holds own records. `@Security` roles still answer `403` first.
- It is fail-closed: no authenticated user means nothing is visible (`401` in REST). Without `prefab-security`, implement `OwnerContextProvider`.
- `bypassAuthorities` (or `prefab.security.owner.bypass-authorities`) lists authorities that see every record, for example `ROLE_ADMIN`.
- One `@Owner` per aggregate, not on polymorphic aggregates. Use `@TenantId` for companies, `@Owner` for users; both can be combined.
- Event handlers and scheduled work use the repository and are not scoped: a handler that creates an owned aggregate must take the owner from the event.
- Test two users and an administrator: own record `200`, foreign record `404` for get, update and delete, own list only, admin sees all.

**Common mistake:** accepting an owner or user id as a request field, or filtering only the list. Use `@Owner`; Thymeleaf screens and downloads use the same generated services.

Details: [owner-scoped records](../feature-guides.md#owner-scoped-records), [`@Owner`](../annotation-reference.md#owner).
