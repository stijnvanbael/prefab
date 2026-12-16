# Prefab Task Recipes

**Part of the [Prefab Developer Guide](../developer-guide.md).** Load this index, then open only the recipe for the
current intent. The [agent cheat sheet](../agent-cheat-sheet.md) is the always-loaded overview; the
[annotation reference](../annotation-reference.md) remains the detailed fallback.

Each recipe has a **750-token budget** (enforced as a 3,000-character Markdown limit). Complete Java examples are
linked to their canonical showcase or processor-test source instead of copied into prose. Those sources are compiled
or exercised by the Maven build, so the recipe cannot silently drift from the tested API.

| Intent | Recipe |
|---|---|
| Add a REST CRUD aggregate | [Aggregate with REST CRUD](aggregate-rest-crud.md) |
| Validate create and update requests | [Validate create and update requests](validate-create-and-update-requests.md) |
| Add a filtered, paged, sorted list | [Filtered, paged and sorted lists](filtered-paged-sorted-lists.md) |
| Implement updates and domain logic | [Updates and domain logic](updates-and-domain-logic.md) |
| Publish domain events | [Publishing events](publishing-events.md) |
| Handle events by creating an aggregate | [Event handling: create](event-handling-create.md) |
| Handle an event by updating one aggregate by reference | [Event handling: update by reference](event-handling-update-by-reference.md) |
| Handle an event across matching aggregates | [Event handling: multicast](event-handling-multicast.md) |
| Add repository queries | [Repository mixins](repository-mixins.md) |
| Choose which frontends expose an operation | [Choose frontends](choose-frontends.md) |
| Browse aggregates in a browser | [Thymeleaf screens](thymeleaf-screens.md) |
| Customize a browser screen page, fragment or field widget | [Thymeleaf overrides](thymeleaf-overrides.md) |
| Create, edit and delete aggregates in a browser | [Thymeleaf forms](thymeleaf-forms.md) |
| Add an own page or navigation links to the browser screens | [Thymeleaf shell](thymeleaf-shell.md) |
| Change colors, fonts or the whole look of the browser screens | [Thymeleaf theme](thymeleaf-theme.md) |
| Start from, or keep, a secure baseline | [Secure default setup](secure-default-setup.md) |
| Secure generated endpoints | [Endpoint security](endpoint-security.md) |
| Throttle clients and limit input sizes | [Limit request rates and input sizes](limit-request-rates-and-input-sizes.md) |
| Upgrade to a new Prefab version | [Upgrade Prefab](upgrade-prefab.md) |
| Stop generating code and own the generated classes | [Leave code generation](eject-generated-code.md) |
| Run the app locally without infrastructure | [Run an application locally](run-app-locally.md) |
| Scope data to a tenant | [Multi-tenancy](multi-tenancy.md) |
| Let each user see only their own records | [Owner-scoped records](owner-scoped-records.md) |
| Upload or download binary data | [Binary fields](binary-fields.md) |
| Track who created or changed an aggregate | [Audit fields](audit-fields.md) |
| Keep a stored field out of responses | [Keep a field out of responses](omit-response-fields.md) |
| Store exact amounts or very large numbers | [Exact amounts and big numbers](decimal-fields.md) |
| Tell client generators about searchable fields, sort and titles | [OpenAPI vendor extensions](openapi-vendor-extensions.md) |
| Test generated endpoints and behavior | [Testing with generated helpers](testing-with-generated-helpers.md) |
