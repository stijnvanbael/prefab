package be.appify.prefab.apiboundary;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaConstructor;
import com.tngtech.archunit.core.domain.JavaMember;
import japicmp.cmp.JarArchiveComparatorOptions;
import japicmp.config.Options;
import japicmp.filter.Filters;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import javassist.ClassPool;
import javassist.CtClass;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * The class filter that a module gives {@code japicmp-maven-plugin}: which types the binary compatibility check
 * compares with the previous release.
 *
 * <p>The filter is evaluated with japicmp's own filter classes, so what this class says is compared is what the build
 * compares. Only name-based filters are evaluated faithfully: japicmp turns an annotation filter into package filters
 * while it reads the {@code package-info} classes of a jar, which a filter evaluated per type cannot reproduce (see
 * {@link #annotationFilters()}).</p>
 *
 * @param includes           the {@code <include>} entries, in order
 * @param excludes           the {@code <exclude>} entries, in order
 * @param includeExclusively whether a package include names exactly one package rather than a package and its
 *                           subpackages
 */
record CompatibilityFilter(List<String> includes, List<String> excludes, boolean includeExclusively) {
    private static final String PLUGIN = "plugin[artifactId='japicmp-maven-plugin']";
    private static final String MODULE_PLUGIN = "/project/build/plugins/" + PLUGIN;
    private static final String MANAGED_PLUGIN = "/project/build/pluginManagement/plugins/" + PLUGIN;

    CompatibilityFilter {
        includes = List.copyOf(includes);
        excludes = List.copyOf(excludes);
    }

    /** Returns the filter that the plugin management of the parent gives every module that runs the check. */
    static CompatibilityFilter managed(Path parentPom) {
        return read(parse(parentPom), MANAGED_PLUGIN, false);
    }

    /**
     * Returns the filter of the module whose {@code pom.xml} is given, if the module runs the check. The module's
     * includes and excludes are the whole filter; {@code includeExclusively} comes from the parent unless the module
     * sets it.
     */
    static Optional<CompatibilityFilter> ofModule(Path modulePom, Path parentPom) {
        var module = parse(modulePom);
        if (nodes(module, MODULE_PLUGIN).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(read(module, MODULE_PLUGIN, managed(parentPom).includeExclusively()));
    }

    private static CompatibilityFilter read(Document pom, String plugin, boolean defaultIncludeExclusively) {
        var parameter = plugin + "/configuration/parameter";
        var includeExclusively = nodes(pom, parameter + "/includeExclusively").stream()
                .findFirst()
                .map(Boolean::parseBoolean)
                .orElse(defaultIncludeExclusively);
        return new CompatibilityFilter(
                nodes(pom, parameter + "/includes/include"),
                nodes(pom, parameter + "/excludes/exclude"),
                includeExclusively);
    }

    /** Whether japicmp compares the type with the previous release. */
    boolean compares(JavaClass type) {
        return filters().includeClass(ctClass(type));
    }

    /** Whether an exclude names the type, or a type that encloses it, by its exact name: an acknowledged break. */
    boolean excludesByName(JavaClass type) {
        for (var current = Optional.of(type); current.isPresent(); current = current.get().getEnclosingClass()) {
            if (excludes.contains(current.get().getName())) {
                return true;
            }
        }
        return false;
    }

    /** Whether a member exclude ({@code Type#member} or {@code Type#member(...)}) names the member. */
    boolean excludesMember(JavaMember member) {
        var name = member.getOwner().getName() + "#" + memberName(member);
        return excludes.stream().anyMatch(exclude -> member instanceof JavaCodeUnit
                ? exclude.startsWith(name + "(")
                : exclude.equals(name));
    }

    /**
     * Returns the annotation filters ({@code @...}). japicmp applies an annotation filter on a {@code package-info} to
     * the package and all its subpackages, and an exclude then wins over a marker on the type, which is not how the
     * tiers resolve.
     */
    List<String> annotationFilters() {
        return Stream.concat(includes.stream(), excludes.stream()).filter(entry -> entry.startsWith("@")).toList();
    }

    private Filters filters() {
        var options = Options.newDefault();
        includes.forEach(include -> options.addIncludeFromArgument(Optional.of(include), includeExclusively));
        excludes.forEach(exclude -> options.addExcludeFromArgument(Optional.of(exclude), false));
        return JarArchiveComparatorOptions.of(options).getFilters();
    }

    private static String memberName(JavaMember member) {
        return member instanceof JavaConstructor ? member.getOwner().getSimpleName() : member.getName();
    }

    private static CtClass ctClass(JavaClass type) {
        var uri = type.getSource()
                .orElseThrow(() -> new IllegalStateException("No class file for " + type.getName()))
                .getUri();
        try (var input = uri.toURL().openStream()) {
            return new ClassPool().makeClass(input);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the class file of " + type.getName() + " at " + uri, e);
        }
    }

    private static Document parse(Path pom) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            return factory.newDocumentBuilder().parse(pom.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + pom, e);
        } catch (ParserConfigurationException | SAXException e) {
            throw new IllegalStateException("Cannot parse " + pom, e);
        }
    }

    private static List<String> nodes(Document document, String path) {
        try {
            var nodes = (NodeList) XPathFactory.newInstance().newXPath()
                    .evaluate(path, document, XPathConstants.NODESET);
            var values = new ArrayList<String>();
            for (var index = 0; index < nodes.getLength(); index++) {
                values.add(nodes.item(index).getTextContent().strip());
            }
            return values;
        } catch (XPathExpressionException e) {
            throw new IllegalStateException("Invalid path " + path, e);
        }
    }
}
