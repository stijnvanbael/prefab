package be.appify.prefab.rewrite;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Option;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.xml.XmlIsoVisitor;
import org.openrewrite.xml.tree.Xml;

/**
 * Sets the version of every {@code be.appify.prefab} parent, dependency, plugin and annotation processor path in a
 * {@code pom.xml} to one exact version.
 *
 * <p>The recipe edits the XML only and never resolves a pom, so it works for a release that has not reached Maven
 * Central yet and gives the same result offline. Versions declared through a property, for example {@code prefab.version}, change the property instead.
 */
public class UpgradePrefabDependencies extends Recipe {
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

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new XmlIsoVisitor<>() {
            private final Set<String> properties = new HashSet<>();

            @Override
            public Xml.Document visitDocument(Xml.Document document, ExecutionContext ctx) {
                if (!"pom.xml".equals(document.getSourcePath().getFileName().toString())) {
                    return document;
                }
                properties.clear();
                new XmlIsoVisitor<Set<String>>() {
                    @Override
                    public Xml.Tag visitTag(Xml.Tag tag, Set<String> found) {
                        referencedVersion(tag)
                                .map(PROPERTY::matcher)
                                .filter(Matcher::matches)
                                .ifPresent(matcher -> found.add(matcher.group(1)));
                        return super.visitTag(tag, found);
                    }
                }.visit(document, properties);
                return super.visitDocument(document, ctx);
            }

            @Override
            public Xml.Tag visitTag(Xml.Tag tag, ExecutionContext ctx) {
                var visited = super.visitTag(tag, ctx);
                if (isProperty(visited)) {
                    return visited.getValue().filter(version::equals).isPresent()
                            ? visited : visited.withValue(version);
                }
                return referencedVersion(visited)
                        .filter(current -> !PROPERTY.matcher(current).matches() && !current.equals(version))
                        .map(current -> visited.withChildValue("version", version))
                        .orElse(visited);
            }

            private boolean isProperty(Xml.Tag tag) {
                return properties.contains(tag.getName())
                        && getCursor().getParentTreeCursor().getValue() instanceof Xml.Tag parent
                        && "properties".equals(parent.getName());
            }
        };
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
