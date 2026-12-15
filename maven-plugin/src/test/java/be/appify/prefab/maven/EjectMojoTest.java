package be.appify.prefab.maven;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.apache.maven.model.Build;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Model;
import org.apache.maven.model.Resource;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class EjectMojoTest {
    private static final String POM = """
            <project>
                <dependencies>
                    <dependency>
                        <groupId>be.appify.prefab</groupId>
                        <artifactId>prefab-annotation-processor</artifactId>
                    </dependency>
                </dependencies>
            </project>
            """;

    @TempDir
    Path directory;
    private MavenProject project;
    private EjectMojo mojo;

    @BeforeEach
    void setUp() throws IOException {
        var pom = directory.resolve("pom.xml");
        Files.writeString(pom, POM);
        project = new MavenProject();
        project.setFile(pom.toFile());
        var build = new Build();
        build.setDirectory(directory.resolve("target").toString());
        build.setOutputDirectory(directory.resolve("target/classes").toString());
        build.setSourceDirectory(directory.resolve("src/main/java").toString());
        build.setTestSourceDirectory(directory.resolve("src/test/java").toString());
        var resources = new Resource();
        resources.setDirectory(directory.resolve("src/main/resources").toString());
        build.addResource(resources);
        project.getModel().setBuild(build);
        project.setOriginalModel(new Model());
        mojo = new EjectMojo();
        mojo.project = project;
        mojo.setLog(new SystemStreamLog());
        var generated = directory.resolve("target/generated-sources/annotations/com/example/NoteService.java");
        Files.createDirectories(generated.getParent());
        Files.writeString(generated, "class NoteService {}");
    }

    @Test
    void ejectsTheProject() throws Exception {
        mojo.execute();

        assertThat(directory.resolve("src/main/java/com/example/NoteService.java")).exists();
        assertThat(Files.readString(directory.resolve("pom.xml"))).doesNotContain("prefab-annotation-processor");
    }

    @Test
    void changesNothingInADryRun() throws Exception {
        mojo.dryRun = true;

        mojo.execute();

        assertThat(directory.resolve("src")).doesNotExist();
        assertThat(Files.readString(directory.resolve("pom.xml"))).isEqualTo(POM);
    }

    @Test
    void ejectsOnlyOnceWhenRunTwice() throws Exception {
        mojo.execute();
        var pom = Files.readString(directory.resolve("pom.xml"));

        mojo.execute();

        assertThat(Files.readString(directory.resolve("pom.xml"))).isEqualTo(pom);
    }

    @Test
    void skipsAModuleWithPomPackaging() throws Exception {
        project.setPackaging("pom");

        mojo.execute();

        assertThat(directory.resolve("src")).doesNotExist();
        assertThat(Files.readString(directory.resolve("pom.xml"))).isEqualTo(POM);
    }

    @Test
    void warnsWhenAParentPomDeclaresTheProcessor() throws Exception {
        var inherited = new Dependency();
        inherited.setGroupId("be.appify.prefab");
        inherited.setArtifactId("prefab-annotation-processor");
        project.getModel().addDependency(inherited);
        var warnings = new ArrayList<String>();
        mojo.setLog(new SystemStreamLog() {
            @Override
            public void warn(CharSequence content) {
                warnings.add(content.toString());
            }
        });

        mojo.execute();

        assertThat(warnings).anyMatch(warning -> warning.contains("declared in a parent pom"));
    }
}
