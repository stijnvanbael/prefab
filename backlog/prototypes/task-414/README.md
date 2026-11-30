# TASK-414 Thymeleaf frontend prototype

This non-reactor prototype tests the view-layer decision in
[decision-017](../../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md). It uses Thymeleaf's real template
engine, with operation-shaped fixture models based on the showcase `Product` and `ProductVariant` aggregates. The
fixtures intentionally do not claim to implement the pending TASK-430 operation model or generate controllers.

The tests render list, detail and create pages for both aggregates. They also prove:

- application templates override a selected theme, which overrides Prefab's built-in templates;
- an application can override a single page, a shared named fragment and one field widget without copying the
  other default rendering; and
- selecting either `light` or `dark` changes the theme template and CSS resource through
  `prefab.thymeleaf.theme` only.

The proposed jar layout is:

```text
META-INF/prefab/themes/<theme-id>/
  templates/prefab/**        # Optional replacements for Prefab template names
  static/prefab/themes/<id>/** # CSS tokens, stylesheets and assets
```

Applications override individual logical template names under `templates/prefab/**`. The built-in library is under
`META-INF/prefab/thymeleaf/templates/prefab/**`. The engine in the prototype models the required resolver order
explicitly instead of depending on classpath jar order.

Run from the repository root:

```shell
mvn -f backlog/prototypes/task-414/pom.xml test
```

This validates template composition and theme resolution, not live service invocation, authorization, CSRF, browser
behavior or generated controller integration. Those remain the responsibility of TASK-415 through TASK-422.
