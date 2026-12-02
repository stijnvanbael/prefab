package be.appify.prefab.apiboundary;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Finds the Prefab types that application-facing material (example sources, recipes, the agent cheat sheet) refers
 * to, and reports those an application may not use.
 */
final class ReferenceScan {
    private static final String PREFAB_PACKAGE = "be.appify.prefab.";
    private static final Pattern QUALIFIED_NAME =
            Pattern.compile("\\bbe\\.appify\\.prefab\\.(?:[a-z][a-z0-9_]*\\.)+[A-Z][A-Za-z0-9_]*(?:\\.[A-Za-z_][A-Za-z0-9_]*)*");
    private static final Pattern BACKTICKED = Pattern.compile("`([A-Z][A-Za-z0-9]+)(?:[.#(<][^`]*)?`");

    private final JavaClasses runtime;

    ReferenceScan(JavaClasses runtime) {
        this.runtime = runtime;
    }

    /** Returns one message per reference in the files that an application must not depend on. */
    List<String> violations(Stream<Path> files, Path root) {
        var messages = new ArrayList<String>();
        files.forEach(file -> messages.addAll(violationsIn(file, root)));
        return messages.stream().sorted().distinct().toList();
    }

    /**
     * Returns one message per backticked type name in the files that is not application-facing. Use it for text that
     * is rendered into application-facing documents, where qualified names may legitimately occur as classpath probes.
     */
    List<String> namedTypeViolations(Stream<Path> files, Path root) {
        return files.flatMap(file -> backtickedInternalNames(read(file), root.relativize(file).toString()).stream())
                .sorted().distinct().toList();
    }

    private List<String> violationsIn(Path file, Path root) {
        var messages = new ArrayList<String>();
        var content = read(file);
        var location = root.relativize(file).toString();
        var matcher = QUALIFIED_NAME.matcher(content);
        while (matcher.find()) {
            resolve(matcher.group()).ifPresent(type -> reportIfNotApplicationFacing(location, type, messages));
        }
        if (file.toString().endsWith(".md")) {
            messages.addAll(backtickedInternalNames(content, location));
        }
        return messages;
    }

    private void reportIfNotApplicationFacing(String location, JavaClass type, List<String> messages) {
        var tier = Tiers.of(type);
        if (!tier.applicationFacing()) {
            messages.add("%s refers to %s, which is %s".formatted(location, type.getName(), tier));
        }
    }

    /** Resolves a (possibly member-qualified) name to the longest prefix that is a runtime type. */
    Optional<JavaClass> resolve(String qualifiedName) {
        var segments = qualifiedName.split("\\.");
        var firstType = firstTypeSegment(segments);
        var packageName = String.join(".", Arrays.copyOfRange(segments, 0, firstType));
        for (var end = segments.length; end > firstType; end--) {
            var binaryName = packageName + "." + String.join("$", Arrays.copyOfRange(segments, firstType, end));
            if (runtime.contain(binaryName)) {
                return Optional.of(runtime.get(binaryName));
            }
        }
        return Optional.empty();
    }

    private static int firstTypeSegment(String[] segments) {
        for (var i = 0; i < segments.length; i++) {
            if (Character.isUpperCase(segments[i].charAt(0))) {
                return i;
            }
        }
        return segments.length;
    }

    private List<String> backtickedInternalNames(String content, String location) {
        var messages = new ArrayList<String>();
        var matcher = BACKTICKED.matcher(content);
        while (matcher.find()) {
            var simpleName = matcher.group(1);
            if (isOnlyNonApplicationFacing(simpleName)) {
                messages.add("%s names `%s`, which is not application-facing".formatted(location, simpleName));
            }
        }
        return messages;
    }

    private boolean isOnlyNonApplicationFacing(String simpleName) {
        var candidates = runtime.stream()
                .filter(RuntimeArtifacts::isPublicType)
                .filter(type -> type.getSimpleName().equals(simpleName))
                .toList();
        return !candidates.isEmpty() && candidates.stream().noneMatch(type -> Tiers.of(type).applicationFacing());
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }
}
