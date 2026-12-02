# Add your own page and navigation to the browser screens

**Budget:** 750 tokens. **Verified example:** [ReportsPage](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/ReportsPage.java) rendered by [ShellScreenTest](../../../thymeleaf/src/test/java/be/appify/prefab/thymeleaf/ShellScreenTest.java).

**Incubating:** may change in any minor release (see the changelog).

With `prefab-thymeleaf`, every generated screen sits in one shell: header, navigation, breadcrumbs and a landing page at `/ui`. Do not copy the layout or the menu markup.

**Steps**
1. Write a `@Controller` for the page and return a template name that starts with `prefab/` (for example `prefab/pages/reports`), stored at `src/main/resources/templates/prefab/pages/reports.html`.
2. Start the template with `th:replace="~{prefab/fragments/layout :: page(~{::title}, ~{::main})}"` and put the content in `<main id="main">`.
3. To list it in the navigation, make a bean implement `NavigationContributor` and return `NavigationEntry.of(key, label, path)`; add `.inGroup(...)` and `.withOrder(...)` as needed.
4. Arrange the generated links with `prefab.thymeleaf.navigation.groups` and `prefab.thymeleaf.navigation.items.<plural>.{group,order,label,hidden}`.

**Rules**
- Every top-level aggregate and view with a list is in the navigation; a child aggregate is reached from its parent. Breadcrumbs follow the URL, so a child's trail is `Home / Parents / Parent / Children / Child`.
- A link is shown only if `entries()` succeeds for the user: put `@PreAuthorize` on it. That only hides the link; the page still needs its own protection.
- `prefab.thymeleaf.title` names the application; `prefab.thymeleaf.home-path` is the landing page (`prefab.thymeleaf.landing=false` to map your own).
- Needs no JavaScript and no model attributes: the layout reads the shell through `#prefab`.

**Test:** GET the page with MockMvc or an `@IntegrationTest` and assert it contains its heading, the skip link and the other navigation links.

**Common mistake:** copying the header into your template. Use the layout fragment so the navigation, breadcrumbs and flash messages stay current.

Details: [Feature Guides 7.22](../feature-guides.md#application-shell-and-navigation).
