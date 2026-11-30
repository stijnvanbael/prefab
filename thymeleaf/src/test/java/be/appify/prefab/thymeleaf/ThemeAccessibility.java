package be.appify.prefab.thymeleaf;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Checks the accessibility rules a Prefab theme can break with its stylesheets (WCAG 2.2 AA): the contrast of its color
 * tokens in the light and the dark scheme, a visible focus indicator and the absence of hard-coded colors in the
 * component styles. Public so that a theme module can run the same checks on its own tokens through the test-jar.
 *
 * <p>Tokens are the custom properties of the first {@code :root} block (light) and of the {@code :root} block inside
 * {@code @media (prefers-color-scheme: dark)}. Colors must be written as {@code #rgb} or {@code #rrggbb}, optionally
 * through {@code var(--other-token)}.
 */
public final class ThemeAccessibility {
    /** The minimum contrast of text (WCAG 1.4.3). */
    public static final double TEXT = 4.5;
    /** The minimum contrast of borders and focus indicators (WCAG 1.4.11, 2.4.13). */
    public static final double COMPONENT = 3.0;

    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern DARK = Pattern.compile(
            "@media\\s*\\(\\s*prefers-color-scheme\\s*:\\s*dark\\s*\\)\\s*\\{(.*?\\})\\s*\\}", Pattern.DOTALL);
    private static final Pattern ROOT = Pattern.compile(":root\\s*\\{(.*?)\\}", Pattern.DOTALL);
    private static final Pattern DECLARATION = Pattern.compile("(--[a-z0-9-]+)\\s*:\\s*([^;]+);");
    private static final Pattern VAR = Pattern.compile("var\\(\\s*(--[a-z0-9-]+)\\s*\\)");
    private static final Pattern HEX = Pattern.compile("#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})");
    private static final Pattern COLOR_LITERAL = Pattern.compile(
            "#[0-9a-fA-F]{3,8}\\b|\\b(?:rgb|rgba|hsl|hsla|hwb|lab|lch|oklab|oklch|color)\\(");
    private static final Pattern OUTLINE_OFF = Pattern.compile("outline\\s*:\\s*(?:none|0)\\b");

    private static final List<Pair> PAIRS = List.of(
            new Pair("--prefab-color-fg", "--prefab-color-bg", TEXT),
            new Pair("--prefab-color-fg", "--prefab-color-surface", TEXT),
            new Pair("--prefab-color-fg", "--prefab-color-highlight", TEXT),
            new Pair("--prefab-color-muted", "--prefab-color-bg", TEXT),
            new Pair("--prefab-color-muted", "--prefab-color-surface", TEXT),
            new Pair("--prefab-color-accent", "--prefab-color-bg", TEXT),
            new Pair("--prefab-color-accent", "--prefab-color-surface", TEXT),
            new Pair("--prefab-color-accent", "--prefab-color-highlight", TEXT),
            new Pair("--prefab-color-danger", "--prefab-color-bg", TEXT),
            new Pair("--prefab-color-danger", "--prefab-color-surface", TEXT),
            new Pair("--prefab-color-accent-contrast", "--prefab-color-accent", TEXT),
            new Pair("--prefab-color-danger-contrast", "--prefab-color-danger", TEXT),
            new Pair("--prefab-color-border", "--prefab-color-bg", COMPONENT),
            new Pair("--prefab-color-border", "--prefab-color-surface", COMPONENT),
            new Pair("--prefab-color-focus", "--prefab-color-bg", COMPONENT),
            new Pair("--prefab-color-focus", "--prefab-color-surface", COMPONENT)
    );

    private ThemeAccessibility() {
    }

    /**
     * Checks the contrast of the tokens, in the light and in the dark scheme.
     *
     * @param stylesheets the token stylesheets in the order they are linked; a later one redefines an earlier one
     * @return one message per pair of tokens that is too faint, undefined or not a color; empty when the tokens pass
     */
    public static List<String> contrastViolations(String... stylesheets) {
        return contrastViolations(1.0, stylesheets);
    }

    /**
     * Checks the contrast of the tokens against a stricter minimum, such as 7:1 for a high-contrast theme.
     *
     * @param factor      the factor to multiply the AA minimum with; 1 for AA
     * @param stylesheets the token stylesheets in the order they are linked
     * @return the violations
     */
    public static List<String> contrastViolations(double factor, String... stylesheets) {
        var light = new LinkedHashMap<String, String>();
        var dark = new LinkedHashMap<String, String>();
        for (var stylesheet : stylesheets) {
            var css = COMMENT.matcher(stylesheet).replaceAll("");
            var darkBlock = DARK.matcher(css);
            var darkTokens = darkBlock.find() ? tokens(darkBlock.group(1)) : Map.<String, String>of();
            var lightTokens = tokens(DARK.matcher(css).replaceAll(""));
            light.putAll(lightTokens);
            dark.putAll(lightTokens);
            dark.putAll(darkTokens);
        }
        var violations = new ArrayList<String>();
        check("light", light, factor, violations);
        check("dark", dark, factor, violations);
        return violations;
    }

    /**
     * Finds colors written into component styles instead of coming from a token.
     *
     * @param css a stylesheet or a template
     * @return the literals found; empty when every color comes from a custom property
     */
    public static List<String> hardCodedColors(String css) {
        var withoutComments = COMMENT.matcher(css).replaceAll("");
        var matcher = COLOR_LITERAL.matcher(withoutComments);
        var found = new ArrayList<String>();
        while (matcher.find()) {
            found.add(matcher.group());
        }
        return found;
    }

    /**
     * Checks that focus is visible: the stylesheet draws an outline on {@code :focus-visible} and never removes it.
     *
     * @param css the component stylesheet
     * @return the violations
     */
    public static List<String> focusViolations(String css) {
        var withoutComments = COMMENT.matcher(css).replaceAll("");
        var violations = new ArrayList<String>();
        if (!withoutComments.contains(":focus-visible")) {
            violations.add("no :focus-visible rule");
        }
        if (!Pattern.compile(":focus-visible[^{]*\\{[^}]*outline\\s*:[^;}]*var\\(--prefab-color-focus\\)")
                .matcher(withoutComments).find()) {
            violations.add("the :focus-visible outline does not use --prefab-color-focus");
        }
        if (OUTLINE_OFF.matcher(withoutComments).find()) {
            violations.add("an outline is switched off");
        }
        return violations;
    }

    /**
     * The contrast ratio of two colors (WCAG 2.x).
     *
     * @param first  a color as {@code #rgb} or {@code #rrggbb}
     * @param second another color
     * @return the ratio, from 1 to 21
     */
    public static double contrast(String first, String second) {
        var a = luminance(first);
        var b = luminance(second);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static void check(String scheme, Map<String, String> tokens, double factor, List<String> violations) {
        for (var pair : PAIRS) {
            var foreground = color(tokens, pair.foreground());
            var background = color(tokens, pair.background());
            if (foreground.isEmpty() || background.isEmpty()) {
                violations.add(scheme + ": " + pair.foreground() + " or " + pair.background()
                        + " is not defined as a #rgb or #rrggbb color");
                continue;
            }
            var minimum = pair.minimum() * factor;
            var ratio = contrast(foreground.get(), background.get());
            if (ratio < minimum) {
                violations.add("%s: %s on %s has contrast %.2f, needs %.1f".formatted(
                        scheme, pair.foreground(), pair.background(), ratio, minimum));
            }
        }
    }

    private static Map<String, String> tokens(String css) {
        var tokens = new LinkedHashMap<String, String>();
        var root = ROOT.matcher(css);
        while (root.find()) {
            var declaration = DECLARATION.matcher(root.group(1));
            while (declaration.find()) {
                tokens.put(declaration.group(1), declaration.group(2).trim());
            }
        }
        return tokens;
    }

    private static Optional<String> color(Map<String, String> tokens, String name) {
        var value = tokens.get(name);
        for (var depth = 0; value != null && depth < 8; depth++) {
            var reference = VAR.matcher(value);
            if (!reference.matches()) {
                return HEX.matcher(value).matches() ? Optional.of(value) : Optional.empty();
            }
            value = tokens.get(reference.group(1));
        }
        return Optional.empty();
    }

    private static double luminance(String hex) {
        var digits = hex.substring(1);
        if (digits.length() == 3) {
            digits = digits.replaceAll("(.)", "$1$1");
        }
        var linear = new double[3];
        for (var i = 0; i < 3; i++) {
            var channel = Integer.parseInt(digits.substring(i * 2, i * 2 + 2), 16) / 255.0;
            linear[i] = channel <= 0.03928 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * linear[0] + 0.7152 * linear[1] + 0.0722 * linear[2];
    }

    private record Pair(String foreground, String background, double minimum) {
    }
}
