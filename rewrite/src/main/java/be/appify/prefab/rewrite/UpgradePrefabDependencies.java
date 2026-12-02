package be.appify.prefab.rewrite;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Option;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.xml.XmlIsoVisitor;
import org.openrewrite.xml.tree.Xml;

/**
 * Sets the version of every {@code be.appify.prefab} parent, dependency, plugin and annotation processor path in the
 * {@code pom.xml} files of an application to one exact version.
 *
 * <p>The recipe edits the XML only and never resolves a pom, so it works for a release that has not reached Maven
 * Central yet and gives the same result offline. A version declared through a property, such as
 * {@code prefab.version}, changes the property, wherever in the application's poms it is defined. When the property
 * is also used by something that is not Prefab, the Prefab reference gets the literal version instead so the other
 * dependency keeps its own.
 */
public class UpgradePrefabDependencies extends ScanningRecipe<UpgradePrefabDependencies.Properties> {
    private static final String GROUP = "be.appify.prefab";
    private static final Set<String> REFERENCES = Set.of("parent", "dependency", "plugin", "path", "extension");
    private static final Pattern PROPERTY = Pattern.compile("\\$\\{([^}]+)}");

    @Option(displayName = "Version", description = "The Prefab version to upgrade to.", example = "0.14.0")
    String version;

    /**
     * Creates the recipe.
     *
     * @param version the Prefab version to upgrade to
     */
    public UpgradePrefabDependencies(String version) {
        this.version = version;
    }

    /**
     * Returns the version the recipe upgrades to.
     *
     * @return the Prefab version
     */
    public String getVersion() {
        return version;
    }

    @Override
    public String getDisplayName() {
        return "Upgrade Prefab dependencies";
    }

    @Override
    public String getDescription() {
        return "Sets the version of every `be.appify.prefab` dependency, plugin and annotation processor path to the "
                + "given version, changing the property when the version is declared through one.";
    }

    /**
     * The property names that Prefab references use, and the ones something else uses too.
     *
     * @param prefab names of properties that hold the version of a Prefab reference
     * @param shared names of properties that another, non-Prefab tag refers to as well
     */
    public record Properties(Set<String> prefab, Set<String> shared) {
        Properties() {
            this(ConcurrentHashMap.newKeySet(), ConcurrentHashMap.newKeySet());
        }
    }

    @Override
    public Properties getInitialValue(ExecutionContext ctx) {
        return new Properties();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Properties properties) {
        return new XmlIsoVisitor<>() {
            @Override
            public Xml.Document visitDocument(Xml.Document document, ExecutionContext ctx) {
                return isPom(document) ? super.visitDocument(document, ctx) : document;
            }

            @Override
            public Xml.Tag visitTag(Xml.Tag tag, ExecutionContext ctx) {
                var references = tag.getValue().map(PROPERTY::matcher).stream()
                        .flatMap(Matcher::results)
                        .map(result -> result.group(1))
                        .toList();
                (isPrefabVersion(getCursor().getParentTreeCursor().getValue(), tag)
                        ? properties.prefab() : properties.shared()).addAll(references);
                return super.visitTag(tag, ctx);
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Properties properties) {
        return new XmlIsoVisitor<>() {
            @Override
            public Xml.Document visitDocument(Xml.Document document, ExecutionContext ctx) {
                return isPom(document) ? super.visitDocument(document, ctx) : document;
            }

            @Override
            public Xml.Tag visitTag(Xml.Tag tag, ExecutionContext ctx) {
                var visited = super.visitTag(tag, ctx);
                if (isUpgradableProperty(visited, properties)) {
                    return visited.getValue().filter(version::equals).isPresent()
                            ? visited : visited.withValue(version);
                }
                return referencedVersion(visited)
                        .filter(current -> shouldReplace(current, properties))
                        .map(current -> visited.withChildValue("version", version))
                        .orElse(visited);
            }

            private boolean shouldReplace(String current, Properties properties) {
                var property = PROPERTY.matcher(current);
                if (!property.matches()) {
                    return !current.equals(version);
                }
                return properties.shared().contains(property.group(1));
            }

            private boolean isUpgradableProperty(Xml.Tag tag, Properties properties) {
                return properties.prefab().contains(tag.getName())
                        && !properties.shared().contains(tag.getName())
                        && getCursor().getParentTreeCursor().getValue() instanceof Xml.Tag parent
                        && "properties".equals(parent.getName());
            }
        };
    }

    private static boolean isPom(Xml.Document document) {
        return "pom.xml".equals(document.getSourcePath().getFileName().toString());
    }

    private static boolean isPrefabVersion(Object parent, Xml.Tag tag) {
        return "version".equals(tag.getName())
                && parent instanceof Xml.Tag owner
                && referencedVersion(owner).isPresent();
    }

    private static Optional<String> referencedVersion(Xml.Tag tag) {
        if (!REFERENCES.contains(tag.getName())) {
            return Optional.empty();
        }
        return tag.getChildValue("groupId")
                .filter(GROUP::equals)
                .flatMap(group -> tag.getChildValue("version"));
    }
}
