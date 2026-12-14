package be.appify.prefab.maven;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pins the build tooling names that applications put in their scripts and CI: the plugin's artifact, goal, properties
 * and defaults are stable within a major version (compatibility policy, "Build tooling and configuration"). A failure
 * here means a break that needs a deprecation cycle and a changelog entry, not a changed assertion.
 */
class BuildToolingContractTest {
    private static final String DESCRIPTOR = "/META-INF/maven/plugin.xml";

    @Test
    void publishesTheStablePluginCoordinates() throws Exception {
        var plugin = descriptor().getDocumentElement();

        assertThat(text(plugin, "groupId")).isEqualTo("be.appify.prefab");
        assertThat(text(plugin, "artifactId")).isEqualTo("prefab-maven-plugin");
        assertThat(text(plugin, "goalPrefix")).isEqualTo("prefab");
    }

    @Test
    void publishesTheInstallAgentGuidanceGoalWithoutRequiringAProject() throws Exception {
        var goal = goal("install-agent-guidance");

        assertThat(text(goal, "requiresProject")).isEqualTo("false");
        assertThat(text(goal, "implementation")).isEqualTo(InstallAgentGuidanceMojo.class.getName());
    }

    @Test
    void publishesTheSbomGoalBoundToPreparePackage() throws Exception {
        var goal = goal("sbom");

        assertThat(text(goal, "phase")).isEqualTo("prepare-package");
        assertThat(text(goal, "implementation")).isEqualTo(SbomMojo.class.getName());
        assertThat(expression(goal, "skip")).isEqualTo("${prefab.sbom.skip}");
        assertThat(defaultValue(goal, "skip")).isEqualTo("false");
    }

    @Test
    void publishesTheConfigureGoalBoundToInitializeWithoutParameters() throws Exception {
        var goal = goal("configure");

        assertThat(text(goal, "phase")).isEqualTo("initialize");
        assertThat(text(goal, "implementation")).isEqualTo(ConfigureMojo.class.getName());
        assertThat(children(goal, "configuration").getFirst().getElementsByTagName("*").getLength())
                .as("the goal takes no user-facing parameters; its only parameter is the read-only project")
                .isEqualTo(1);
    }

    @Test
    void keepsTheDocumentedPropertiesAndDefaults() throws Exception {
        var goal = goal("install-agent-guidance");

        assertThat(expression(goal, "directory")).isEqualTo("${prefab.agent.directory}");
        assertThat(expression(goal, "targets")).isEqualTo("${prefab.agent.targets}");
        assertThat(defaultValue(goal, "targets")).isEqualTo("claude,agents");
    }

    @Test
    void acceptsEveryDocumentedTarget() {
        assertThat(GuidanceTarget.parse("claude,agents,copilot,cursor")).hasSize(4);
        assertThat(GuidanceTarget.parse("claude,agents")).hasSize(2);
    }

    private static Element goal(String name) throws Exception {
        var mojos = descriptor().getElementsByTagName("mojo");
        for (var i = 0; i < mojos.getLength(); i++) {
            var mojo = (Element) mojos.item(i);
            if (name.equals(text(mojo, "goal"))) {
                return mojo;
            }
        }
        throw new AssertionError("The plugin has no goal " + name);
    }

    private static String expression(Element goal, String parameter) {
        var configuration = children(goal, "configuration").getFirst();
        return children(configuration, parameter).getFirst().getTextContent();
    }

    private static String defaultValue(Element goal, String parameter) {
        var configuration = children(goal, "configuration").getFirst();
        return ((Element) children(configuration, parameter).getFirst()).getAttribute("default-value");
    }

    private static String text(Element parent, String child) {
        return children(parent, child).getFirst().getTextContent().trim();
    }

    private static List<Element> children(Element parent, String name) {
        var result = new ArrayList<Element>();
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && name.equals(element.getTagName())) {
                result.add(element);
            }
        }
        return result;
    }

    private static Document descriptor() throws IOException, ParserConfigurationException, SAXException {
        try (InputStream stream = BuildToolingContractTest.class.getResourceAsStream(DESCRIPTOR)) {
            assertThat(stream).as("the generated plugin descriptor " + DESCRIPTOR).isNotNull();
            return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stream);
        }
    }
}
