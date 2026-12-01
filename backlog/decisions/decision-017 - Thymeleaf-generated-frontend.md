---
id: decision-017
title: Thymeleaf generated frontend architecture, theming and customization
date: '2026-11-30'
status: accepted
related_tasks:
  - TASK-414
  - TASK-415
  - TASK-416
  - TASK-417
  - TASK-418
  - TASK-419
  - TASK-420
  - TASK-421
  - TASK-422
  - TASK-430
  - TASK-425
  - TASK-426
---

## Context

Decision-016 makes a frontend a plugin that adapts the shared operation model to the generated application services.
TASK-414 must choose how the Thymeleaf frontend renders its screens without creating a second API, coupling screens
to REST controllers, or generating large amounts of application-specific HTML. The showcase has a useful pair for
testing the contract: `Product` has filters, a `Reference<Category>` and a downloadable image; `ProductVariant` is
parent-scoped under `Product`. `Customer.internalNote` also demonstrates that response omission and screen
visibility are different concerns.

The accepted contract already assigns the frontend id `Frontend.THYMELEAF`, default policy `ALL_PUBLIC`, and
controller generation to TASK-430. This decision covers presentation and customization only.

## Decision

### Generated code and shared templates

- `prefab-thymeleaf` generates a thin screen controller for each exposed aggregate and `@ViewOf` view, from the
  immutable operation model. Its routes are UI routes (for example `/ui/products` and
  `/ui/products/{id}/edit`), not copied REST paths. The controller binds form/query values, calls the generated
  service directly and builds a frontend-owned screen model from operation input/result metadata.
- A controller owns the relevant list, detail, form and action routes for that aggregate/view; it is not one
  generated controller per individual page or operation. Parent-child routes preserve the parent path and let the
  generated service enforce parent scoping.
- The module ships a shared library of Thymeleaf pages, fragments and type widgets. It does not generate
  aggregate-specific HTML. Shared templates iterate over the operation model's request fields and
  `ClassManifest.responseFields()`; `@Omit` fields are never rendered.
- The resulting screen model is frontend-owned. No shared REST response DTO or REST controller is reused.

### Template identifiers and resolution

Each screen is addressed by a stable logical name derived from the fully qualified aggregate/view type and screen
kind. Fragments and widgets have stable logical names as well. A logical name resolves in this order:

1. application resources under `templates/prefab/**`;
2. resources from the one configured theme under
   `META-INF/prefab/themes/<theme-id>/templates/prefab/**`;
3. Prefab defaults under `META-INF/prefab/thymeleaf/templates/prefab/**`.

The frontend must implement this order explicitly; it must not rely on classpath jar order or Spring's implicit
resource order. An application can therefore replace one page, one named fragment, or one widget without copying
the rest of the screen. Per-field widget candidates precede per-Java-type candidates within each layer, while the
application layer precedes the theme layer, which precedes defaults.

A default renderer iterates the fields supplied at runtime, so adding a field does not require updating an
application page override. The implementation must generate a screen manifest and provide a validation hook that
reports stale/unknown application and theme override names clearly in tests or at startup; a now-unreferenced
override must not be silently ignored. TASK-419 owns the exact diagnostics and copy/eject command.

### Themes and static resources

- Application configuration selects one theme with `prefab.thymeleaf.theme`; the default is `default`. An unknown
  theme id or duplicate theme id on the runtime classpath fails startup with a message naming the id.
- A theme is a normal dependency jar, optionally containing templates, CSS custom-property tokens, stylesheets,
  images and a small descriptor under `META-INF/prefab/themes/<theme-id>/`. Theme templates use the same logical
  names as Prefab defaults. Application overrides always win.
- Prefab supplies a default CSS file with documented custom properties for colors, typography, spacing, radii,
  focus and components. The default has no npm, Sass or other build-step requirement. Its light/dark token values
  follow `prefers-color-scheme` by default; a theme may supply its own equivalent. Configuration selects the theme
  family, not the user's light/dark preference.
- Since Spring Boot does not automatically publish arbitrary resources beneath `META-INF` as web assets, the module
  must expose the selected theme's static resources through a narrow resource handler, with application resources
  taking precedence. It must not expose arbitrary jar paths.

### Interaction, metadata and safety

- Pages are server-rendered, and list filter, sort and page state stays in the URL. Forms use normal POST and
  post/redirect/get; all essential workflows work without JavaScript. Optional htmx enhancement may request the same
  server-rendered fragments, but the frontend is not a SPA and has no default remote script dependency.
- Session authentication, Spring Security CSRF, output escaping and operation `Access` are respected. The generated
  screen adapter enforces authorization from `Access` (decision-016); validation and parent scoping remain service
  responsibilities as TASK-425 and TASK-426 land. Reference pickers and navigation must call only operations
  available to the current user and tenant; they must not create an alternate unscoped lookup path.
- Presentation metadata does not change the REST contract. `@Omit` controls response exposure; screen-only hiding
  is separate. Message bundles are the primary source for localized screen/field labels, help text and enum labels,
  with humanized names as readable defaults. Existing `@Doc` descriptions can supply help text. Record component
  order is the default field order. Reference display-field metadata uses an explicit configured value when present,
  otherwise an unambiguous conventional candidate (`name`, `title` or `label`); an ambiguous or missing candidate
  is diagnosed instead of displaying an opaque ID silently. TASK-420 owns the final key convention and any
  annotation needed for ambiguous metadata.

## Options considered

| Option | Verdict |
|---|---|
| Generate Thymeleaf files per aggregate at annotation-processing time | Rejected: field additions create source/resource churn and make upgrades and partial customization brittle. |
| Put all screens and presentation logic in one generated controller | Rejected: poor separation of endpoint behavior from templates, difficult to extend and not aligned with the frontend operation model. |
| Have Thymeleaf call the generated REST controllers over loopback HTTP | Rejected: needless serialization/network hop, REST dependency and duplicated authentication/authorization boundary. |
| Let applications replace only complete pages | Rejected: a small visual change would fork all default markup and lose framework improvements. |
| Depend on incidental Spring/classpath resolver ordering | Rejected: theme and application jars can be ordered differently by packaging; precedence must be deterministic and tested. |
| Generate CSS from a frontend build (Sass/Tailwind) as the default | Rejected: forces an unrelated toolchain onto server-rendered users. Themes may opt into their own build before packaging. |
| Make htmx or a JavaScript SPA mandatory | Rejected: server-rendered pages, links and forms meet the baseline and provide a simpler accessibility and deployment story. |
| Reuse `@Omit` for screen visibility | Rejected: it changes response exposure for every frontend, not just presentation. |
| Add labels/order/display metadata only as core annotations | Rejected as the default: message bundles and conventions cover most presentation needs without coupling domain records to one UI. Use annotations only where TASK-420 finds no suitable convention. |

## Prototype evidence and limits

`backlog/prototypes/task-414` uses Thymeleaf's Spring template engine and explicit application/theme/default resolver
ordering. Its tests render list, detail and create pages for operation-shaped `Product` and `ProductVariant`
fixtures, exercise an application page/fragment/field-widget override, and switch between two theme jars' resource
layouts mirrored as resources on the prototype classpath using only the selected theme id. The fixtures intentionally
do not package separate theme jars or claim to implement TASK-430 or generate controllers. CSS resource presence and
URLs are checked; serving those resources over HTTP belongs to TASK-418.

## Consequences

- TASK-415 through TASK-422 implement the generated adapter, shared templates, theming, override validation,
  presentation metadata, security and showcase/test support according to this decision.
- TASK-420 must finalize metadata bundle keys and reference display-field diagnostics before the corresponding
  public metadata contract ships.
- TASK-419 must provide template manifest validation and a documented way to copy/eject one default template.
- TASK-418 must verify the static resource handler and WCAG contrast/focus/labels for each built-in theme.
- The prototype is evidence for composition and resolution only, not for generated services, security, form
  validation, CSRF, browser behavior or a packaged theme dependency. Those are implementation acceptance criteria.

## Implementation notes (TASK-415)

- The generated controller is named `{Name}ScreenController` and lives in `{package}.infrastructure.thymeleaf`. It is
  annotated with the runtime marker `@PrefabScreens`, a `@Controller` stereotype that also scopes the HTML error handling
  to screen controllers.
- The per-type logical template name uses the fully qualified type (`prefab/screens/<fully.qualified.Type>/<kind>`), as
  stated above, not the simple kebab name of the prototype, so equal simple names in different packages cannot collide.
- A parent's detail screen lists its children through `ChildSectionProvider` beans implemented by the children's generated
  controllers, so no generated controller depends on another one.
- Polymorphic aggregates get no screens yet (TASK-435).

## Implementation notes (TASK-416)

- Forms are built at runtime from the generated **request record** of the operation (`FormBuilder` reflects over the
  record; `FormBinder` binds the submitted text back), not from per-aggregate HTML or per-field generated code. The
  generated controller only supplies a `FormDefinition` (request type, `@Doc`/`@Example`, which fields are references,
  file rules) and the service call. A new parameter therefore appears as a new input without an override update.
- Logical template names added: screens `form` and `confirm` (`prefab/screens/{type}/form`), inputs
  `prefab/inputs/{text,number,boolean,date,time,date-time,enum,reference,binary,group,list}` and fragments
  `prefab/fragments/{field,label,field-description,flash}`. TASK-419 owns overriding and validating them.
- Until TASK-425 lands the controller validates the request record itself and maps both its violations and a service's
  `ConstraintViolationException` to inputs. Upload constraints (`@FileSize`, `@ContentType`, `@NotNull` on a `Binary`
  parameter) are not on the request record, so the form enforces them from the operation parameter.
- A reference picker is served by the controller of the referenced aggregate (`ReferenceChoiceProvider`), which carries
  the access rule of that aggregate's list, so no form calls another aggregate's service unscoped. `@Autocomplete` is not
  used: it yields field values, not ids.
- A rejected form is `422` (`409` for a conflict); success is post/redirect/get with a flash message.

## Implementation notes (TASK-417)

- The shell is shared templates and runtime classes, not generated per aggregate: `prefab/fragments/{layout,header,
  breadcrumbs,shell-style}` and `prefab/screens/landing`, reached by every page as the expression object `#prefab`.
- Generated controllers contribute a `NavigationEntry` (top-level aggregates and views with a list, with the list's access
  rule) through `NavigationContributor`, and their route through `ScreenRouteProvider`. Applications add pages with their own
  `NavigationContributor` bean and the layout fragment; configuration lives under `prefab.thymeleaf.navigation.*`.
- Breadcrumbs are derived from the request path and the registered routes, so a child's trail follows its `@Parent` path
  without extra generated code.

## Implementation notes (TASK-418)

- Tokens and component styles are static files, `META-INF/prefab/thymeleaf/static/{tokens,components}.css`, not an inline
  fragment: the old `prefab/fragments/shell-style` is replaced by `prefab/fragments/styles`, which links the stylesheets
  (a Content-Security-Policy can forbid inline styles). Token names are `--prefab-color-*`, `--prefab-font-*`,
  `--prefab-gap*`, `--prefab-radius`, `--prefab-border-width`, `--prefab-target-size` and `--prefab-focus-*`.
- A theme is discovered by its `META-INF/prefab/themes/<id>/theme.properties` (`name`, `description`, `stylesheets`). The
  built-in `default` theme has a descriptor too, so a second jar that defines `default` fails like any duplicate. An unknown,
  malformed or duplicate id fails startup naming the id (`PrefabThemes`).
- The resolver order is application (10), selected theme (15), Prefab (20). A type-specific screen page
  (`prefab/screens/{type}/{kind}`) may come from the application or the selected theme.
- Static files are served at `/prefab/theme/**` by `PrefabThemeResources` from three fixed locations in order: the
  application's `static/prefab/theme/`, the theme's `static/` and Prefab's `static/`. Only the selected theme is exposed.
- `prefab.thymeleaf.stylesheets` lists the application's own stylesheets, linked last, so brand colors need no copy of the
  tokens.
- `ThemeAccessibilityTest` checks the default theme: contrast of every token pair in both schemes (text 4.5:1, borders and
  focus 3:1), a visible `:focus-visible` outline, no literal color in templates or components, and a label for every input of
  the forms and filters. The checker (`ThemeAccessibility`) ships in the module's test-jar, which the example theme
  `examples/theme-high-contrast` uses with a 7:1 minimum. Automated checks do not replace a manual review of focus order,
  zoom and screen readers.
