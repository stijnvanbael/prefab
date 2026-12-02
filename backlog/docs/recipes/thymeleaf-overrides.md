# Customize browser screens

**Budget:** 750 tokens. **Verified examples:** [override resolution and stale-path tests](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/TemplateOverridesTest.java) and [rendered page overrides](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/DetailScreenTest.java).

**Incubating:** may change in any minor release (see the changelog).

Add templates under `src/main/resources/templates/prefab/`. Resolution is application > selected theme > Prefab defaults.

**Choose the smallest override**

| Need | Path and fragment |
|---|---|
| Replace one page | `screens/<fully.qualified.Type>/<kind>.html` |
| Replace one page part | `fragments/screens/<type>/<kind>/<slot>.html`; keep its slot name and arguments |
| Display one field | `widgets/fields/<type>/<field-path>.html`, fragment `value(field)` |
| Display a Java type | `widgets/types/<fully.qualified.JavaType>.html`, fragment `value(field)` |
| Customize a form input | Use the matching `inputs/fields/` or `inputs/types/` path and fragment `input(field)` |

Slots: list (`heading`, `filters`, `table`, `pagination`), detail (`heading`, `actions`, `fields`, `children`), form
(`heading`, `errors`, `fields`, `actions`), confirm (`heading`, `message`, `actions`). A field path uses dots for nested
records and `[]` for collection elements, e.g. `address.city` or `locations[].latitude`. Within each layer a field path
wins over a Java type; then lookup proceeds to the next layer. Uncustomized fields and slots keep their shared defaults.

For a complete starting point, run:

```shell
java -cp <path-to-prefab-thymeleaf.jar> be.appify.prefab.thymeleaf.TemplateEjector com.example.Book detail src/main/resources
```

The command accepts `list`, `detail`, `form` and `confirm`, creates the type-specific page, and refuses to overwrite an existing
file. At startup Prefab checks application and selected-theme page, fragment and widget paths against generated screen
metadata; removed fields or slots and unsupported types fail with the stale template paths. See
[extension point guide §8.12](../extension-points.md#812-thymeleaf-page-fragment-and-widget-overrides).
