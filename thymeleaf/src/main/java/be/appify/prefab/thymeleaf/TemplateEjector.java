package be.appify.prefab.thymeleaf;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Copies a built-in screen into an application's template directory without replacing an existing override.
 */
public final class TemplateEjector {
    private static final Set<String> SCREENS = Set.of("list", "detail", "form", "confirm");
    private static final Pattern TYPE = Pattern.compile(
            "[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*(\\.[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}]*)+");

    private TemplateEjector() {
    }

    /**
     * Copies a screen. Arguments are the fully qualified aggregate or view name, screen kind, and application
     * resources directory.
     *
     * @param args command arguments
     * @throws IOException when the template cannot be read or written
     */
    public static void main(String[] args) throws IOException {
        if (args.length != 3 || !TYPE.matcher(args[0]).matches() || !SCREENS.contains(args[1])) {
            throw new IllegalArgumentException(
                    "Usage: TemplateEjector <fully.qualified.Type> <list|detail|form|confirm> <resources-directory>");
        }
        var target = Path.of(args[2]).resolve("templates").resolve("prefab").resolve("screens")
                .resolve(args[0]).resolve(args[1] + ".html");
        var source = "/META-INF/prefab/thymeleaf/templates/prefab/screens/" + args[1] + ".html";
        try (var template = TemplateEjector.class.getResourceAsStream(source)) {
            if (template == null) {
                throw new IOException("Built-in screen template not found: " + source);
            }
            Files.createDirectories(target.getParent());
            Files.copy(template, target);
        }
        System.out.println("Copied " + source + " to " + target);
    }
}
