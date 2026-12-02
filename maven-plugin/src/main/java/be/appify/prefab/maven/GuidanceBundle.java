package be.appify.prefab.maven;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Optional;
import java.util.Properties;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * The guidance files shipped inside this plugin, keyed by their path in the Prefab repository
 * (for example {@code backlog/docs/agent-cheat-sheet.md}).
 *
 * <p>The files are copied into the plugin at build time, so the bundle always describes the Prefab version of the
 * plugin that carries it.
 *
 * @param version the Prefab version the guidance describes
 * @param files   repository path to file content
 */
public record GuidanceBundle(String version, SortedMap<String, byte[]> files) {
    private static final String ROOT = "agent-guidance";
    private static final String VERSION_FILE = "version.properties";

    /**
     * Creates a bundle.
     *
     * @param version the Prefab version the guidance describes
     * @param files   repository path to file content
     */
    public GuidanceBundle {
        files = Collections.unmodifiableSortedMap(new TreeMap<>(files));
    }

    /**
     * Loads the bundle that was packaged with this plugin.
     *
     * @return the bundled guidance
     */
    public static GuidanceBundle fromClasspath() {
        return fromClasspath(GuidanceBundle.class.getClassLoader());
    }

    /**
     * Loads the bundle from the classpath of a class loader.
     *
     * @param loader the class loader that can see {@code agent-guidance/version.properties}
     * @return the bundled guidance
     */
    public static GuidanceBundle fromClasspath(ClassLoader loader) {
        var marker = loader.getResource(ROOT + "/" + VERSION_FILE);
        if (marker == null) {
            throw new IllegalStateException("The plugin contains no agent guidance (" + ROOT + "/" + VERSION_FILE + ")");
        }
        try {
            var uri = marker.toURI();
            if ("jar".equals(uri.getScheme())) {
                var jar = Path.of(new URI(uri.getRawSchemeSpecificPart().split("!", 2)[0]));
                try (var fileSystem = FileSystems.newFileSystem(jar)) {
                    return read(fileSystem.getPath("/" + ROOT));
                }
            }
            return read(Path.of(uri).getParent());
        } catch (URISyntaxException | IOException e) {
            throw new IllegalStateException("Cannot read the agent guidance packaged with the plugin", e);
        }
    }

    /**
     * Reads a bundle from a directory laid out like the packaged one: {@code version.properties} plus files below
     * their repository path.
     *
     * @param root the directory
     * @return the bundle
     */
    public static GuidanceBundle read(Path root) {
        var properties = new Properties();
        try (InputStream in = Files.newInputStream(root.resolve(VERSION_FILE))) {
            properties.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + root.resolve(VERSION_FILE), e);
        }
        var version = properties.getProperty("version");
        if (version == null || version.isBlank()) {
            throw new IllegalStateException(VERSION_FILE + " in " + root + " has no version");
        }
        var files = new TreeMap<String, byte[]>();
        try (Stream<Path> paths = Files.walk(root)) {
            for (var path : paths.filter(Files::isRegularFile).toList()) {
                var relative = relativePath(root, path);
                if (!relative.equals(VERSION_FILE)) {
                    files.put(relative, Files.readAllBytes(path));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the guidance files in " + root, e);
        }
        return new GuidanceBundle(version.strip(), files);
    }

    /**
     * Returns the text of a bundled file.
     *
     * @param path repository path
     * @return the content, or empty when the bundle does not contain the file
     */
    public Optional<String> text(String path) {
        return Optional.ofNullable(files.get(path)).map(bytes -> new String(bytes, StandardCharsets.UTF_8));
    }

    /**
     * Tells whether a path is a bundled file or a directory that contains bundled files.
     *
     * @param path repository path
     * @return {@code true} when the bundle holds the file or something below the directory
     */
    public boolean contains(String path) {
        return files.containsKey(path) || files.keySet().stream().anyMatch(file -> file.startsWith(path + "/"));
    }

    private static String relativePath(Path root, Path file) {
        var parts = new ArrayList<String>();
        root.relativize(file).forEach(part -> parts.add(part.toString()));
        return String.join("/", parts);
    }
}
