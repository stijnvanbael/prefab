package be.appify.prefab.processor;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BuildLayoutTest {
    private static final Path ROOT = Path.of("/work/app");

    @Test
    void defaultsToTheTargetDirectoryOfTheModule() {
        var layout = BuildLayout.of(ROOT, Map.of(), Optional.empty());

        assertThat(layout.buildDirectory()).isEqualTo(Path.of("/work/app/target"));
        assertThat(layout.testSourcesDirectory()).isEqualTo(Path.of("/work/app/target/prefab-test-sources"));
    }

    @Test
    void followsTheBuildDirectoryOfTheMainClassOutput() {
        var layout = BuildLayout.of(ROOT, Map.of(), Optional.of(Path.of("/work/app/build/maven/classes")));

        assertThat(layout.buildDirectory()).isEqualTo(Path.of("/work/app/build/maven"));
        assertThat(layout.testSourcesDirectory()).isEqualTo(Path.of("/work/app/build/maven/prefab-test-sources"));
    }

    @Test
    void followsTheBuildDirectoryOfTheTestClassOutput() {
        var layout = BuildLayout.of(ROOT, Map.of(), Optional.of(Path.of("/out/app/test-classes")));

        assertThat(layout.buildDirectory()).isEqualTo(Path.of("/out/app"));
    }

    @Test
    void ignoresAClassOutputThatIsNotAMavenOne() {
        var layout = BuildLayout.of(ROOT, Map.of(), Optional.of(Path.of("/work/app/out/production/app")));

        assertThat(layout.buildDirectory()).isEqualTo(Path.of("/work/app/target"));
    }

    @Test
    void takesTheTestSourcesDirectoryFromTheOptionRelativeToTheModuleRoot() {
        var layout = BuildLayout.of(ROOT, Map.of("prefab.testSources.dir", "generated/tests"),
                Optional.of(Path.of("/work/app/target/classes")));

        assertThat(layout.testSourcesDirectory()).isEqualTo(Path.of("/work/app/generated/tests"));
        assertThat(layout.buildDirectory()).isEqualTo(Path.of("/work/app/target"));
    }

    @Test
    void takesAnAbsoluteTestSourcesDirectoryFromTheOptionAsItIs() {
        var layout = BuildLayout.of(ROOT, Map.of("prefab.testSources.dir", "/elsewhere/tests"), Optional.empty());

        assertThat(layout.testSourcesDirectory()).isEqualTo(Path.of("/elsewhere/tests"));
    }

    @Test
    void ignoresABlankOption() {
        var layout = BuildLayout.of(ROOT, Map.of("prefab.testSources.dir", " "), Optional.empty());

        assertThat(layout.testSourcesDirectory()).isEqualTo(Path.of("/work/app/target/prefab-test-sources"));
    }
}
