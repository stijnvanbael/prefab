# Change the colors or the whole look of the browser screens

**Budget:** 750 tokens. **Verified example:** [HighContrastThemeTest](../../../examples/theme-high-contrast/src/test/java/be/appify/prefab/example/theme/HighContrastThemeTest.java) checks the theme jar [`examples/theme-high-contrast`](../../../examples/theme-high-contrast).

**Incubating:** may change in any minor release (see the changelog).

With `prefab-thymeleaf`, every color, font, spacing and focus style is a CSS custom property (`--prefab-color-accent`, `--prefab-font-size`, `--prefab-gap`, …) and no template styles anything. Never edit templates or add `<style>` or `style=` to change the look.

**A few colors (most common)**
1. Create `src/main/resources/static/css/brand.css` that redefines only the tokens you change in `:root`, and the dark values inside `@media (prefers-color-scheme: dark) { :root { … } }`.
2. Add `prefab.thymeleaf.stylesheets: [/css/brand.css]`. It is linked after Prefab's own stylesheets, so everything else stays.

**A reusable theme**
1. Make a jar with `META-INF/prefab/themes/<id>/theme.properties` (`name=`, `stylesheets=` for extra files) and optionally `static/` (tokens, CSS, images) and `templates/prefab/**`.
2. Add the jar and set `prefab.thymeleaf.theme: <id>`. Files in `static/` are served at `/prefab/theme/**`; a `tokens.css` there replaces Prefab's.

**Rules**
- Resolution: the application's `templates/prefab/**` and `static/prefab/theme/**` win over the selected theme, which wins over Prefab. One theme per application.
- Light and dark follow the user's `prefers-color-scheme`; configuration does not choose them.
- Keep text contrast at 4.5:1 and borders and focus at 3:1 for every token pair you change; check hex values, do not guess.
- An unknown or duplicate theme id fails the startup naming the id. With Spring Security, permit `/prefab/theme/**`.

**Test:** GET a screen and assert it links your stylesheet after `tokens.css` and `components.css`, GET the stylesheet and assert 200, and assert the page has no `<style` or ` style=`.

**Common mistake:** copying `components.css` or a template to change a color. Redefine the token.

Details: [Feature Guides 7.22](../feature-guides.md#themes).
