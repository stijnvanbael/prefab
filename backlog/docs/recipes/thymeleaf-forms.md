# Create, edit and delete aggregates in a browser

**Budget:** 750 tokens. **Verified example:** [Booking](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/fixture/Booking.java) and [Product](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/fixture/Product.java) submitted by [FormScreenTest](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/FormScreenTest.java).

**Incubating:** may change in any minor release (see the changelog).

With `prefab-thymeleaf`, every public `@Create`, `@Update` and `@Delete` becomes a server-rendered form built from its request record. Do not write controllers, HTML or error handling.

**Steps**
1. Add `prefab-thymeleaf` and put Bean Validation constraints on the operation parameters (`@NotBlank`, `@Size`, `@Min`, `@Positive`, `@Email`, `@Pattern`).
2. Recompile. `@Create` is `GET`/`POST /ui/{plural}/new`; `@Update` with parameters is `/ui/{plural}/{id}/{command}`, prefilled with the stored values; `@Update` without parameters is a button on the detail screen; `@Delete` asks for confirmation at `/ui/{plural}/{id}/delete`.
3. Read the "Screens" section of `target/prefab/agent-context.md` for the routes.

**Rules**
- Inputs follow the record: enums are selects, nested records groups, `List`s rows (empty rows are dropped), `Binary` a file input (`@ContentType`, `@FileSize` are checked by the form).
- A `Reference<T>` is a select of what the user may list through `T`'s screens; without a list it asks for the id.
- Invalid input answers `422` with the form again, a message per input and everything typed; success redirects (`302`) with a one-time message.
- Generated handlers and services enforce each operation's `@Security`; unavailable forms, actions and cancel links are not rendered.
- When `prefab-security` is present, built-in unsafe forms receive Spring Security's CSRF token through `th:action`; the browser uses session-based form login, separate from the stateless JWT API.
- `@Doc` becomes help text, `@Example` a placeholder; `@Omit` fields are never shown or prefilled.
- Field labels and help resolve using `prefab.<fully.qualified.Type>.<field>.label` and `.help`; help falls back to `@Doc`. Enum choices use `prefab.enum.<fully.qualified.Enum>.<CONSTANT>.label`.
- Operations with REST path keys, scalar `ViewCommands` bodies and polymorphic aggregates get no form yet.

**Test:** `@Mock` the generated `{Aggregate}Service`, POST with MockMvc and assert the redirect or validation feedback; also assert an unauthorized role does not see protected controls.

**Common mistake:** adding validation by hand in a handler or template. Constraints on the parameters already drive the inputs and the errors.

Details: [Feature Guides 7.22](../feature-guides.md#722-thymeleaf-screens).
