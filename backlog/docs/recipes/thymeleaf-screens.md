# Browse aggregates in a browser

**Budget:** 750 tokens. **Verified example:** [Product](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/fixture/Product.java) rendered by [ListScreenTest](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/ListScreenTest.java) and [DetailScreenTest](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/DetailScreenTest.java).

Add `prefab-thymeleaf`: every public `@GetList` and `@GetById` of an aggregate or `@ViewOf` view becomes a server-rendered page. Do not write controllers or HTML.

**Steps**
1. Add the `prefab-thymeleaf` dependency.
2. Give the aggregate `@GetList` (with `@Filter` fields and `sorted`) and `@GetById`; add `@Download` for a binary field.
3. Recompile. Screens are `GET /ui/{plural}` (list) and `GET /ui/{plural}/{id}` (detail); a `@Parent` child lives under `/ui/{parents}/{parentId}/{plural}` and is listed on its parent's detail screen.
**Rules**
- Fields come from the response fields, so `@Omit` fields never appear on a screen.
- Use `@ScreenField(order = n)` to order fields and `@ScreenField(hidden = true)` to hide them only from list/detail; unlike `@Omit`, neither changes REST responses.
- Use `@DisplayField("sku")` when a referenced aggregate has no unique text field named `name`, `title` or `label`. Missing or ambiguous choices are diagnosed instead of rendered as opaque IDs.
- Localize labels with `prefab.<fully.qualified.Type>.<field>.label`, titles with `prefab.<fully.qualified.Type>.title`, and enum values with `prefab.enum.<fully.qualified.Enum>.<CONSTANT>.label`; dates and numbers use the request locale. `ScreenMessages.missingTranslations(manifest, messageSource, locale)` checks generated keys. For Spring Boot, include `messages.properties` even when entries are only in locale-specific bundles. See [Feature Guides 7.22](../feature-guides.md#722-thymeleaf-screens) for help keys and fallback rules.
- Page, size, sort and every filter stay in the URL query string (`/ui/products?brand=Acme&sort=price,desc&page=1`); there is one input per `@Filter` operator and no JavaScript is needed.
- A `Reference<T>` links to the detail screen of `T` when it has one; a `Binary` links to its `@Download`.
- Unknown ids and children under the wrong parent answer `404` with an error page; access follows `@Security` like REST.
- Replace one screen with `src/main/resources/templates/prefab/screens/{fully.qualified.Type}/list.html` (or `detail.html`); everything else keeps the shared pages.
- `frontends` and `Exposure.INTERNAL` apply as for REST (see [Choose frontends](choose-frontends.md)); see [Thymeleaf overrides](thymeleaf-overrides.md) to eject or customize templates.

**Test:** GET the page with MockMvc and assert its fields, filters and omitted data.

**Common mistake:** sorting by a column the list does not offer. Unknown sort properties are ignored, not passed to the service.
