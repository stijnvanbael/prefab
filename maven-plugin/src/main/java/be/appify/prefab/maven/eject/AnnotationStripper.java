package be.appify.prefab.maven.eject;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;

/**
 * Removes the Prefab annotations that only the annotation processor reads from a Java source file.
 *
 * <p>An annotation is removed when it lives in the Prefab annotation package and is not retained at run time. The
 * ones that are retained ({@code @Event}, {@code @Versioned}, {@code @PreviousName} and the like) stay: the Prefab
 * runtime reads them by reflection, so removing them would change what the application does.
 *
 * <p>The source is parsed, not matched with a regular expression, so an annotation is removed with all its arguments
 * and the imports that only it needed go with it. Everything else in the file is kept as it was written.
 */
final class AnnotationStripper {
    static final String PREFAB_ANNOTATIONS = "be.appify.prefab.core.annotations.";

    private static final Pattern PREFAB_IMPORT = Pattern.compile(
            "\\s*import\\s+be\\.appify\\.prefab\\.[\\w.]*\\.(\\w+)\\s*;\\s*");
    private static final Pattern LINE = Pattern.compile("[^\\n]*(\\n|$)");

    private final ClassLoader classes;
    private final String packagePrefix;

    AnnotationStripper(ClassLoader classes, String packagePrefix) {
        this.classes = classes;
        this.packagePrefix = packagePrefix;
    }

    /**
     * Creates a stripper for the annotations of Prefab.
     *
     * @param classes loads the annotation types of the project, to read how long each is retained
     * @return the stripper
     */
    static AnnotationStripper forPrefab(ClassLoader classes) {
        return new AnnotationStripper(classes, PREFAB_ANNOTATIONS);
    }

    /**
     * Strips a source file.
     *
     * @param file  the file
     * @param write whether to write the stripped source back; a dry run only reports
     * @return whether the file held annotations to remove
     */
    boolean strip(Path file, boolean write) {
        var source = read(file);
        var stripped = strip(source);
        if (stripped.equals(source)) {
            return false;
        }
        if (write) {
            write(file, stripped);
        }
        return true;
    }

    /**
     * Strips the text of a source file.
     *
     * @param source the source
     * @return the source without the annotations that only the processor reads
     */
    String strip(String source) {
        var removals = parse(source).map(parsed -> new Annotations(parsed, source).find()).orElse(List.of());
        if (removals.isEmpty()) {
            return source;
        }
        var result = new StringBuilder(source);
        removals.stream().sorted(Comparator.comparingInt(Removal::start).reversed())
                .forEach(removal -> result.delete(removal.start(), removal.end()));
        return removeUnusedImports(result.toString(), removals);
    }

    private static String removeUnusedImports(String source, List<Removal> removals) {
        var removedText = String.join("\n", removals.stream().map(Removal::text).toList());
        var result = new StringBuilder();
        var lines = LINE.matcher(source);
        while (lines.find()) {
            var line = lines.group();
            if (!unusedImport(line, removedText, source)) {
                result.append(line);
            }
        }
        return result.toString();
    }

    private static boolean unusedImport(String line, String removedText, String source) {
        var matcher = PREFAB_IMPORT.matcher(line);
        if (!matcher.matches()) {
            return false;
        }
        var name = matcher.group(1);
        return mentions(removedText, name) && source.lines()
                .filter(other -> !other.stripLeading().startsWith("import "))
                .noneMatch(other -> mentions(other, name));
    }

    private static boolean mentions(String text, String name) {
        return Pattern.compile("\\b" + Pattern.quote(name) + "\\b").matcher(text).find();
    }

    private Optional<Parsed> parse(String source) {
        var compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException("Ejecting needs Maven to run on a JDK: a JRE cannot read Java sources");
        }
        var task = (JavacTask) compiler.getTask(null, null, diagnostic -> { }, List.of("-proc:none"), null,
                List.of(new StringSource(source)));
        try {
            var units = task.parse().iterator();
            return units.hasNext() ? Optional.of(new Parsed(task, units.next())) : Optional.empty();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot parse the source", e);
        }
    }

    private Optional<Class<?>> load(String name) {
        try {
            return Optional.of(Class.forName(name, false, classes));
        } catch (ClassNotFoundException | LinkageError notAvailable) {
            return Optional.empty();
        }
    }

    private static RetentionPolicy retention(Class<?> annotation) {
        return Optional.ofNullable(annotation.getAnnotation(Retention.class))
                .map(Retention::value)
                .orElse(RetentionPolicy.CLASS);
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }

    private static void write(Path file, String content) {
        try {
            Files.writeString(file, content);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write " + file, e);
        }
    }

    private record Parsed(JavacTask task, CompilationUnitTree tree) {
    }

    /** A range of the source to delete, and the annotation it held. */
    private record Removal(int start, int end, String text) {
    }

    /** Finds the annotations to remove, outermost first: one that is removed hides the ones inside it. */
    private final class Annotations extends TreeScanner<Void, Void> {
        private final CompilationUnitTree tree;
        private final String source;
        private final SourcePositions positions;
        private final List<Removal> found = new ArrayList<>();

        private Annotations(Parsed parsed, String source) {
            this.tree = parsed.tree();
            this.source = source;
            this.positions = Trees.instance(parsed.task()).getSourcePositions();
        }

        List<Removal> find() {
            scan(tree, null);
            return found;
        }

        @Override
        public Void visitAnnotation(AnnotationTree annotation, Void ignored) {
            if (!processorOnly(annotation)) {
                return super.visitAnnotation(annotation, ignored);
            }
            var start = (int) positions.getStartPosition(tree, annotation);
            var end = (int) positions.getEndPosition(tree, annotation);
            found.add(widen(start, end));
            return null;
        }

        private boolean processorOnly(AnnotationTree annotation) {
            return qualifiedName(annotation.getAnnotationType().toString())
                    .filter(name -> name.startsWith(packagePrefix))
                    .flatMap(AnnotationStripper.this::load)
                    .filter(type -> type.isAnnotation() && retention(type) != RetentionPolicy.RUNTIME)
                    .isPresent();
        }

        private Optional<String> qualifiedName(String name) {
            if (name.contains(".")) {
                return Optional.of(name);
            }
            var imports = tree.getImports().stream()
                    .map(ImportTree::getQualifiedIdentifier)
                    .map(Object::toString)
                    .toList();
            return imports.stream().filter(imported -> imported.endsWith("." + name)).findFirst()
                    .or(() -> imports.stream()
                            .filter(imported -> imported.endsWith(".*"))
                            .map(imported -> imported.substring(0, imported.length() - 1) + name)
                            .filter(candidate -> load(candidate).isPresent())
                            .findFirst());
        }

        /** Widens a range to the whole line when the annotation is alone on it, else to the spaces after it. */
        private Removal widen(int start, int end) {
            var lineStart = source.lastIndexOf('\n', start - 1) + 1;
            var newline = source.indexOf('\n', end);
            var lineEnd = newline == -1 ? source.length() : newline + 1;
            var text = source.substring(start, end);
            if (source.substring(lineStart, start).isBlank() && source.substring(end, lineEnd).isBlank()) {
                return new Removal(lineStart, lineEnd, text);
            }
            var stop = end;
            while (stop < source.length() && (source.charAt(stop) == ' ' || source.charAt(stop) == '\t')) {
                stop++;
            }
            return new Removal(start, stop, text);
        }
    }

    private static final class StringSource extends SimpleJavaFileObject {
        private final String content;

        private StringSource(String content) {
            super(URI.create("string:///Source.java"), JavaFileObject.Kind.SOURCE);
            this.content = content;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return content;
        }
    }
}
