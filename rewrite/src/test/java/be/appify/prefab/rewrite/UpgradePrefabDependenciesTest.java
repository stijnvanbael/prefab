package be.appify.prefab.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.openrewrite.xml.Assertions.xml;

class UpgradePrefabDependenciesTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UpgradePrefabDependencies("0.14.0"));
    }

    private static SourceSpecs pom(String before) {
        return xml(before, spec -> spec.path("pom.xml"));
    }

    private static SourceSpecs pom(String before, String after) {
        return xml(before, after, spec -> spec.path("pom.xml"));
    }

    @Test
    void upgradesTheBomImportAndLeavesVersionlessDependenciesAlone() {
        rewriteRun(pom("""
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <dependencyManagement>
                        <dependencies>
                            <dependency>
                                <groupId>be.appify.prefab</groupId>
                                <artifactId>prefab-bom</artifactId>
                                <version>0.13.2</version>
                                <type>pom</type>
                                <scope>import</scope>
                            </dependency>
                        </dependencies>
                    </dependencyManagement>
                    <dependencies>
                        <dependency>
                            <groupId>be.appify.prefab</groupId>
                            <artifactId>prefab-core</artifactId>
                        </dependency>
                    </dependencies>
                </project>
                """, """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <dependencyManagement>
                        <dependencies>
                            <dependency>
                                <groupId>be.appify.prefab</groupId>
                                <artifactId>prefab-bom</artifactId>
                                <version>0.14.0</version>
                                <type>pom</type>
                                <scope>import</scope>
                            </dependency>
                        </dependencies>
                    </dependencyManagement>
                    <dependencies>
                        <dependency>
                            <groupId>be.appify.prefab</groupId>
                            <artifactId>prefab-core</artifactId>
                        </dependency>
                    </dependencies>
                </project>
                """));
    }

    @Test
    void upgradesLiteralVersionsOfEveryPrefabReference() {
        rewriteRun(pom("""
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>be.appify.prefab</groupId>
                            <artifactId>prefab-core</artifactId>
                            <version>0.13.2</version>
                        </dependency>
                        <dependency>
                            <groupId>org.example</groupId>
                            <artifactId>other</artifactId>
                            <version>0.13.2</version>
                        </dependency>
                    </dependencies>
                    <build>
                        <plugins>
                            <plugin>
                                <artifactId>maven-compiler-plugin</artifactId>
                                <configuration>
                                    <annotationProcessorPaths>
                                        <path>
                                            <groupId>be.appify.prefab</groupId>
                                            <artifactId>prefab-annotation-processor</artifactId>
                                            <version>0.13.2</version>
                                        </path>
                                    </annotationProcessorPaths>
                                </configuration>
                            </plugin>
                        </plugins>
                    </build>
                </project>
                """, """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>be.appify.prefab</groupId>
                            <artifactId>prefab-core</artifactId>
                            <version>0.14.0</version>
                        </dependency>
                        <dependency>
                            <groupId>org.example</groupId>
                            <artifactId>other</artifactId>
                            <version>0.13.2</version>
                        </dependency>
                    </dependencies>
                    <build>
                        <plugins>
                            <plugin>
                                <artifactId>maven-compiler-plugin</artifactId>
                                <configuration>
                                    <annotationProcessorPaths>
                                        <path>
                                            <groupId>be.appify.prefab</groupId>
                                            <artifactId>prefab-annotation-processor</artifactId>
                                            <version>0.14.0</version>
                                        </path>
                                    </annotationProcessorPaths>
                                </configuration>
                            </plugin>
                        </plugins>
                    </build>
                </project>
                """));
    }

    @Test
    void upgradesThePropertyThatHoldsThePrefabVersion() {
        rewriteRun(pom("""
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <properties>
                        <prefab.version>0.13.2</prefab.version>
                        <other.version>0.13.2</other.version>
                    </properties>
                    <dependencies>
                        <dependency>
                            <groupId>be.appify.prefab</groupId>
                            <artifactId>prefab-core</artifactId>
                            <version>${prefab.version}</version>
                        </dependency>
                    </dependencies>
                </project>
                """, """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <properties>
                        <prefab.version>0.14.0</prefab.version>
                        <other.version>0.13.2</other.version>
                    </properties>
                    <dependencies>
                        <dependency>
                            <groupId>be.appify.prefab</groupId>
                            <artifactId>prefab-core</artifactId>
                            <version>${prefab.version}</version>
                        </dependency>
                    </dependencies>
                </project>
                """));
    }

    @Test
    void leavesAnAlreadyUpgradedPomUnchanged() {
        rewriteRun(pom("""
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>be.appify.prefab</groupId>
                            <artifactId>prefab-core</artifactId>
                            <version>0.14.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """));
    }

    @Test
    void givesAPrefabReferenceTheLiteralVersionWhenThePropertyIsShared() {
        rewriteRun(pom("""
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <properties>
                        <library.version>0.13.2</library.version>
                    </properties>
                    <dependencies>
                        <dependency>
                            <groupId>be.appify.prefab</groupId>
                            <artifactId>prefab-core</artifactId>
                            <version>${library.version}</version>
                        </dependency>
                        <dependency>
                            <groupId>org.example</groupId>
                            <artifactId>other</artifactId>
                            <version>${library.version}</version>
                        </dependency>
                    </dependencies>
                </project>
                """, """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>app</artifactId>
                    <version>1.0.0</version>
                    <properties>
                        <library.version>0.13.2</library.version>
                    </properties>
                    <dependencies>
                        <dependency>
                            <groupId>be.appify.prefab</groupId>
                            <artifactId>prefab-core</artifactId>
                            <version>0.14.0</version>
                        </dependency>
                        <dependency>
                            <groupId>org.example</groupId>
                            <artifactId>other</artifactId>
                            <version>${library.version}</version>
                        </dependency>
                    </dependencies>
                </project>
                """));
    }

    @Test
    void upgradesAPropertyDefinedInTheParentAndUsedInAChild() {
        rewriteRun(
                xml("""
                        <project>
                            <modelVersion>4.0.0</modelVersion>
                            <groupId>com.example</groupId>
                            <artifactId>parent</artifactId>
                            <version>1.0.0</version>
                            <packaging>pom</packaging>
                            <properties>
                                <prefab.version>0.13.2</prefab.version>
                            </properties>
                        </project>
                        """, """
                        <project>
                            <modelVersion>4.0.0</modelVersion>
                            <groupId>com.example</groupId>
                            <artifactId>parent</artifactId>
                            <version>1.0.0</version>
                            <packaging>pom</packaging>
                            <properties>
                                <prefab.version>0.14.0</prefab.version>
                            </properties>
                        </project>
                        """, spec -> spec.path("pom.xml")),
                xml("""
                        <project>
                            <modelVersion>4.0.0</modelVersion>
                            <parent>
                                <groupId>com.example</groupId>
                                <artifactId>parent</artifactId>
                                <version>1.0.0</version>
                            </parent>
                            <artifactId>child</artifactId>
                            <dependencies>
                                <dependency>
                                    <groupId>be.appify.prefab</groupId>
                                    <artifactId>prefab-core</artifactId>
                                    <version>${prefab.version}</version>
                                </dependency>
                            </dependencies>
                        </project>
                        """, spec -> spec.path("child/pom.xml")));
    }
}
