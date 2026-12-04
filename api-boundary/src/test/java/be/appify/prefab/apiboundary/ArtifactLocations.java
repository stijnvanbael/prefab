package be.appify.prefab.apiboundary;

import java.net.URI;
import java.util.Optional;
import java.util.regex.Pattern;

/** Maps the location of a class to the Maven artifact it belongs to, for both jars and build directories. */
final class ArtifactLocations {
    private static final Pattern LOCATION = Pattern.compile(
            "/(?:prefab-(?<jar>[a-z-]+?)-\\d[^/]*?(?<!-tests)\\.jar|(?<dir>[a-z-]+)/target/classes)(?:!/.*|/.*)?$");

    private ArtifactLocations() {
    }

    /** Returns the artifact id without the {@code prefab-} prefix, e.g. {@code kafka} or {@code annotation-processor}. */
    static Optional<String> artifactOf(URI uri) {
        var matcher = LOCATION.matcher(uri.toString());
        if (!matcher.find()) {
            return Optional.empty();
        }
        return Optional.of(matcher.group("jar") != null ? matcher.group("jar") : matcher.group("dir"));
    }
}
