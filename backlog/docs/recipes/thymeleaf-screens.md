# Browse aggregates in a browser

**Budget:** 750 tokens. **Verified example:** [Product](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/fixture/Product.java) rendered by [ListScreenTest](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/ListScreenTest.java) and [DetailScreenTest](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/DetailScreenTest.java).

**Incubating:** may change in any minor release (see the changelog).

Add `prefab-thymeleaf`: each public `@GetList` and `@GetById` of an aggregate or `@ViewOf` view becomes a server-rendered page. Do not write controllers or HTML.

**Steps**
1. Add the `prefab-thymeleaf` dependency.
2. Give the aggregate `@GetList` (with `@Filter` fields and `sorted`) and `@GetById`; add `@Download` for a binary field.
3. Recompile. Screens are `GET /ui/{plural}` (list) and `GET /ui/{plural}/{id}` (detail); a `@Parent` child lives under `/ui/{parents}/{parentId}/{plural}` and is listed on its parent's detail screen.
**Rules**
- Fields come from the response fields, so `@Omit` fields never appear on a screen.
- Use `@ScreenField(order = n)` to order fields and `@ScreenField(hidden = true)` to hide them only from list/detail; unlike `@Omit`, neither changes REST responses.
- Use `@DisplayField("sku")` when a referenced aggregate has no unique text field named `name`, `title` or `label`. Missing or ambiguous choices are diagnosed instead of rendered as opaque IDs.
- Localize labels with `prefab.<Type>.<field>.label`, titles with `prefab.<Type>.title`, and enum values with `prefab.enum.<Enum>.<CONSTANT>.label`; dates and numbers use the request locale. Check keys with `ScreenMessages.missingTranslations(...)`. Spring Boot also needs base `messages.properties`. See [Feature Guides 7.22](../feature-guides.md#722-thymeleaf-screens) for help and fallback rules.
- Page, size, sort and every filter stay in the URL query string (`/ui/products?brand=Acme&sort=price,desc&page=1`); there is one input per `@Filter` operator and no JavaScript.
- A `Reference<T>` link requires read access; a binary link requires detail and `@Download` access.
- Handlers enforce `@Security`; inaccessible links, actions, navigation and breadcrumbs vanish.
- Lists, details, pickers, children and totals use generated services, which scope tenants.
- With `prefab-security`, browser login uses sessions and forms use CSRF; the JWT API remains stateless. Built-ins escape output.
- Replace one screen with `src/main/resources/templates/prefab/screens/{fully.qualified.Type}/list.html` (or `detail.html`); everything else keeps the shared pages.
- `frontends` and `Exposure.INTERNAL` apply as for REST (see [Choose frontends](choose-frontends.md)); see [Thymeleaf overrides](thymeleaf-overrides.md) to eject or customize templates.

**Test:** Assert rendered fields/filters, omitted data and that a denied role sees no protected links/actions.

**Common mistake:** sorting by an unlisted field (ignored, not sent to the service).
