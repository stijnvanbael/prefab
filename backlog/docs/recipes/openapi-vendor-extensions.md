# Describe entities in the OpenAPI document

**Budget:** 750 tokens. **Verified example:** [Product aggregate](../../../examples/showcase/src/main/java/be/appify/prefab/example/showcase/catalog/Product.java) and the [document assertions](../../../examples/showcase-inmemory/src/test/java/be/appify/prefab/example/showcase/LocalApplicationSmokeTest.java).

Add `prefab-openapi` and `prefab-rest`. Prefab then adds optional `x-prefab-*` vendor extensions to `/v3/api-docs`, so a client generator learns what the annotations already say. Configure the behaviour with the existing annotations; there is nothing to write for the document itself.

| Extension | On | Comes from |
|---|---|---|
| `x-prefab-aggregate` | schema, each operation of the entity | the aggregate or view name, such as `Product` |
| `x-prefab-kind` | schema | `aggregate`, `view`, or `internal` |
| `x-prefab-view-of` | schema of a view | the aggregate of `@ViewOf` |
| `x-prefab-searchable` | property | a `@Filter(operator = FULL_TEXT)` field |
| `x-prefab-sortable` | property | stored text, number, date, boolean or enum field, when the aggregate has `@GetList` |
| `x-prefab-default-sort` | schema | `@GetList(sorted = ...)`, as `name,asc` (a list for several orders) |
| `x-prefab-title-field` | schema | `@DisplayField`, else the only text field named `name`, `title` or `label` |
| `title` | property | the property name as a label (`unitPrice` becomes `Unit price`); an explicit Swagger `title` wins |

**Rules**
- The value of `x-prefab-aggregate` is the entity name, not the schema key (`ProductResponse`). Find the schema by the name `{Entity}Response`, or by the view class name.
- `internal` only appears for an `Exposure.INTERNAL` aggregate that exposes an operation explicitly; fully internal aggregates are not in the document at all.
- Extensions are absent when there is nothing to say. Never rely on one being present.
- Polymorphic aggregates only get the entity-level extensions, not the property-level ones.

**Test:** read `/v3/api-docs` and assert the extension, as the linked test does.

**Common mistake:** annotating a hand-written controller or schema with `x-prefab-*`. They are generated for Prefab aggregates and views only.

Details: [OpenAPI vendor extensions](../generated-artefacts.md#openapi-vendor-extensions).
