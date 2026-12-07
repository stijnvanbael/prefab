package be.appify.prefab.rewrite;

import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;

/**
 * Builds templates that add a Prefab annotation by its simple name.
 *
 * <p>The application's classpath still holds the previous Prefab release while a recipe runs, so the annotation
 * is declared as a stub for the template. That gives the added annotation a resolved type, which lets the calling
 * recipe add the import with {@code maybeAddImport} instead of leaving a fully qualified name in the source.
 */
final class AnnotationTemplates {
    private AnnotationTemplates() {
    }

    /**
     * Creates a template for {@code @SimpleName(arguments)}.
     *
     * @param annotation the fully qualified annotation name
     * @param elements the annotation element declarations of the stub, such as {@code String value();}
     * @param arguments the annotation arguments including parentheses, or an empty string for a marker annotation
     * @return the template
     */
    static JavaTemplate of(String annotation, String elements, String arguments) {
        var split = annotation.lastIndexOf('.');
        var stub = "package %s; public @interface %s { %s }"
                .formatted(annotation.substring(0, split), annotation.substring(split + 1), elements);
        return JavaTemplate.builder("@" + annotation.substring(split + 1) + arguments)
                .imports(annotation)
                .javaParser(JavaParser.fromJavaVersion().dependsOn(stub))
                .build();
    }
}
