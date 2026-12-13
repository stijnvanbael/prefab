import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.CRC32;
import java.util.zip.ZipFile;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

final class ReleaseBundle {
    private static final String GROUP_PATH = "be/appify/prefab/";
    private static final Pattern NAME = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");
    private static final Pattern VERSION = Pattern.compile(
            "(?:0|[1-9][0-9]*)\\.(?:0|[1-9][0-9]*)\\.(?:0|[1-9][0-9]*)"
                    + "(?:-(?:[0-9A-Za-z-]*[A-Za-z-][0-9A-Za-z-]*|0|[1-9][0-9]*)"
                    + "(?:\\.(?:[0-9A-Za-z-]*[A-Za-z-][0-9A-Za-z-]*|0|[1-9][0-9]*))*)?");
    private static final String POM_NAMESPACE = "http://maven.apache.org/POM/4.0.0";
    /** What Central rejects a deployment for; a POM with a parent in the bundle may inherit all but the name. */
    private static final Map<String, List<String>> POM_METADATA = Map.of(
            "url", List.of("url"),
            "licenses", List.of("licenses", "license"),
            "developers", List.of("developers", "developer"),
            "scm", List.of("scm", "url"));
    /**
     * The checksums Central requires. SHA-256 and SHA-512 are deliberately not allowed: they add two files per
     * artifact, and the number of files in a release counts against a monthly publishing budget.
     */
    private static final Map<String, String> CHECKSUMS = Map.of(".md5", "MD5", ".sha1", "SHA-1");

    private ReleaseBundle() {}

    static byte[] validate(Path manifest, Path bundle, String version) throws IOException {
        if (!VERSION.matcher(version).matches() || version.endsWith("-SNAPSHOT")) {
            throw new IllegalArgumentException("Invalid release version: " + version);
        }
        var payloads = expectedPayloads(manifest, version);
        byte[] bytes = Files.readAllBytes(bundle);
        var entries = readEntries(bytes);
        var allowed = new HashSet<String>();
        var required = new HashSet<String>();
        for (String payload : payloads) {
            required.add(payload);
            required.add(payload + ".asc");
            required.add(payload + ".md5");
            required.add(payload + ".sha1");
            allowed.addAll(required);
        }
        var missing = new HashSet<>(required);
        missing.removeAll(entries.keySet());
        var unexpected = new HashSet<>(entries.keySet());
        unexpected.removeAll(allowed);
        if (!missing.isEmpty() || !unexpected.isEmpty()) {
            throw new IllegalArgumentException("Bundle mismatch: missing=" + sorted(missing)
                    + ", unexpected=" + sorted(unexpected));
        }
        for (String payload : payloads) {
            if (entries.get(payload).length == 0 || entries.get(payload + ".asc").length == 0) {
                throw new IllegalArgumentException("Empty payload or signature: " + payload);
            }
            for (var checksum : CHECKSUMS.entrySet()) {
                String path = payload + checksum.getKey();
                if (entries.containsKey(path)) {
                    verifyChecksum(entries.get(payload), entries.get(path), checksum.getValue(), path);
                }
            }
        }
        verifyPoms(entries, payloads, version);
        System.out.printf("Verified %d files for %d artifacts in %s%n",
                entries.size(), payloads.size(), bundle);
        return bytes;
    }

    /** Checks what Central validates in each deployed POM, so that a rejection shows up before anything is pushed. */
    private static void verifyPoms(Map<String, byte[]> entries, Set<String> payloads, String version) {
        var problems = new ArrayList<String>();
        for (String payload : payloads) {
            if (!payload.endsWith(".pom")) {
                continue;
            }
            Element pom = parsePom(entries.get(payload), payload);
            if (new String(entries.get(payload), StandardCharsets.UTF_8).contains("-SNAPSHOT")) {
                problems.add(payload + " refers to a snapshot version");
            }
            if (child(pom, "name").isEmpty()) {
                problems.add(payload + " has no name");
            }
            for (var metadata : POM_METADATA.entrySet()) {
                if (!hasMetadata(pom, metadata.getValue(), entries, version)) {
                    problems.add(payload + " has no " + metadata.getKey());
                }
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException("Maven Central requires complete POM metadata: " + sorted(problems));
        }
    }

    private static boolean hasMetadata(Element pom, List<String> path, Map<String, byte[]> entries,
            String version) {
        Element element = pom;
        for (String name : path) {
            element = child(element, name).orElse(null);
            if (element == null) {
                return parent(pom, entries, version)
                        .map(parent -> hasMetadata(parent, path, entries, version))
                        .orElse(false);
            }
        }
        return true;
    }

    private static Optional<Element> parent(Element pom, Map<String, byte[]> entries, String version) {
        return child(pom, "parent")
                .flatMap(parent -> child(parent, "artifactId"))
                .map(Element::getTextContent)
                .map(String::strip)
                .map(artifact -> GROUP_PATH + artifact + "/" + version + "/" + artifact + "-" + version + ".pom")
                .filter(entries::containsKey)
                .map(path -> parsePom(entries.get(path), path));
    }

    private static Element parsePom(byte[] content, String path) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler());
            return builder.parse(new ByteArrayInputStream(content)).getDocumentElement();
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new IllegalArgumentException("Invalid POM XML: " + path, e);
        }
    }

    private static Optional<Element> child(Element parent, String name) {
        for (var node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && element.getLocalName().equals(name)
                    && POM_NAMESPACE.equals(element.getNamespaceURI())) {
                return Optional.of(element);
            }
        }
        return Optional.empty();
    }

    private static Set<String> expectedPayloads(Path manifest, String version) throws IOException {
        var payloads = new HashSet<String>();
        var coordinates = new HashSet<String>();
        for (String line : Files.readAllLines(manifest, StandardCharsets.UTF_8)) {
            line = line.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] fields = line.split("\\s+");
            if (fields.length < 2 || fields.length > 3 || !NAME.matcher(fields[0]).matches()
                    || !(fields[1].equals("pom") || fields[1].equals("jar"))
                    || (fields.length == 3 && (!fields[1].equals("jar") || !NAME.matcher(fields[2]).matches()))
                    || !coordinates.add(fields[0])) {
                throw new IllegalArgumentException("Invalid or duplicate manifest entry: " + line);
            }
            String base = GROUP_PATH + fields[0] + "/" + version + "/" + fields[0] + "-" + version;
            payloads.add(base + ".pom");
            // The CycloneDX SBOM of every published artifact, parent and BOM included (TASK-526).
            payloads.add(base + "-cyclonedx.json");
            if (fields[1].equals("jar")) {
                payloads.add(base + ".jar");
                payloads.add(base + "-sources.jar");
                payloads.add(base + "-javadoc.jar");
                if (fields.length == 3) {
                    payloads.add(base + "-" + fields[2] + ".jar");
                }
            }
        }
        if (payloads.isEmpty()) {
            throw new IllegalArgumentException("Artifact manifest is empty");
        }
        return payloads;
    }

    private static Map<String, byte[]> readEntries(byte[] bytes) throws IOException {
        var entries = new HashMap<String, byte[]>();
        Path temporary = Files.createTempFile("prefab-central-bundle-", ".zip");
        try {
            Files.write(temporary, bytes);
            try (var zip = new ZipFile(temporary.toFile())) {
                var iterator = zip.entries();
                while (iterator.hasMoreElements()) {
                    ZipEntry entry = iterator.nextElement();
                    String name = entry.getName().replace('\\', '/');
                    if (name.startsWith("/") || name.contains("//") || name.contains("../")
                            || name.contains("./") || name.isEmpty()) {
                        throw new IllegalArgumentException("Invalid bundle path: " + name);
                    }
                    if (entry.isDirectory()) {
                        continue;
                    }
                    byte[] content;
                    try (var stream = zip.getInputStream(entry)) {
                        content = stream.readAllBytes();
                    }
                    var crc = new CRC32();
                    crc.update(content);
                    if (crc.getValue() != entry.getCrc()) {
                        throw new IllegalArgumentException("Invalid ZIP checksum: " + name);
                    }
                    if (entries.putIfAbsent(name, content) != null) {
                        throw new IllegalArgumentException("Duplicate bundle entry: " + name);
                    }
                }
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("Bundle is empty");
        }
        return entries;
    }

    private static void verifyChecksum(byte[] payload, byte[] value, String algorithm, String path) {
        try {
            String expected = HexFormat.of().formatHex(MessageDigest.getInstance(algorithm).digest(payload));
            String actual = new String(value, StandardCharsets.US_ASCII).strip();
            if (!expected.equalsIgnoreCase(actual)) {
                throw new IllegalArgumentException("Invalid checksum: " + path);
            }
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Missing checksum algorithm: " + algorithm, e);
        }
    }

    private static List<String> sorted(Collection<String> values) {
        var result = new ArrayList<>(values);
        result.sort(String::compareTo);
        return result;
    }
}
