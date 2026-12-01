# Browse aggregates in a browser

**Budget:** 750 tokens. **Verified example:** [Product](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/fixture/Product.java) rendered by [ListScreenTest](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/ListScreenTest.java) and [DetailScreenTest](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/DetailScreenTest.java).

Add `prefab-thymeleaf`: every public `@GetList` and `@GetById` of an aggregate or `@ViewOf` view becomes a server-rendered page. Do not write controllers or HTML.

**Steps**
1. Add the `prefab-thymeleaf` dependency.
2. Give the aggregate `@GetList` (with `@Filter` fields and `sorted`) and `@GetById`; add `@Download` for a binary field.
3. Recompile. Screens are `GET /ui/{plural}` (list) and `GET /ui/{plural}/{id}` (detail); a `@Parent` child lives under `/ui/{parents}/{parentId}/{plural}` and is listed on its parent's detail screen.
4. Read the "Screens" section of `target/prefab/agent-context.md` for the routes.

**Rules**
- Fields come from the response fields, so `@Omit` fields never appear on a screen.
- Page, size, sort and every filter stay in the URL query string (`/ui/products?brand=Acme&sort=price,desc&page=1`); there is one input per `@Filter` operator and no JavaScript is needed.
- A `Reference<T>` links to the detail screen of `T` when it has one; a `Binary` links to its `@Download`.
- Unknown ids and children under the wrong parent answer `404` with an error page; access follows `@Security` like REST.
- Replace one screen with `src/main/resources/templates/prefab/screens/{fully.qualified.Type}/list.html` (or `detail.html`); everything else keeps the shared pages.
- To start from Prefab's default page, run `java -cp <path-to-prefab-thymeleaf.jar> be.appify.prefab.thymeleaf.TemplateEjector com.example.Product detail src/main/resources`. The command also accepts `list`, `form` and `confirm`, creates the type-specific override, and refuses to overwrite an existing file. Use the `prefab-thymeleaf` jar matching your dependency version.
- `frontends` and `Exposure.INTERNAL` apply as for REST (see Choose frontends).

**Test:** `@Mock` the generated `{Aggregate}Service` and GET the page with MockMvc, or use an `@IntegrationTest` and assert the HTML for the title, the filter inputs and the absence of omitted fields.

**Common mistake:** sorting by a column the list does not offer. Unknown sort properties are ignored, not passed to the service.

Details: [Feature Guides 7.22](../feature-guides.md#722-thymeleaf-screens).
