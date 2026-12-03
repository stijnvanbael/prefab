package be.appify.prefab.apiboundary;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.net.URI;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The classes of the published runtime artifacts: everything an application has on its runtime classpath, as opposed
 * to the annotation processor and its plugins, which TASK-367 covers.
 */
final class RuntimeArtifacts {
    /** Maven artifact ids of the published runtime artifacts, without the {@code prefab-} prefix. */
    static final List<String> ARTIFACTS = List.of(
            "core", "rest", "test", "postgres", "mongodb", "security", "openapi", "async-api", "thymeleaf", "streams",
            "streams-engine", "avro", "streams-kafka", "streams-pubsub", "streams-postgres", "streams-mongodb",
            "streams-sns-sqs");

    private static final Pattern LOCATION = Pattern.compile(
            "/(?:prefab-(?<jar>[a-z-]+?)-\\d[^/]*?(?<!-tests)\\.jar|(?<dir>[a-z-]+)/target/classes)(?:!/.*|/.*)?$");

    private static volatile JavaClasses cached;

    private RuntimeArtifacts() {
    }

    /** Returns every class of the runtime artifacts, including their {@code package-info} classes. */
    static JavaClasses classes() {
        var result = cached;
        if (result == null) {
            result = new ClassFileImporter()
                    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                    .withImportOption(location -> location.asURI() != null && isRuntimeArtifact(location.asURI()))
                    .withImportOption(location -> {
                        var path = location.asURI().toString();
                        return !path.contains("/be/appify/prefab/processor/")
                                || path.contains("/be/appify/prefab/processor/thymeleaf/");
                    })
                    .importPackages("be.appify.prefab");
            cached = result;
        }
        return result;
    }

    static boolean isPublicType(JavaClass type) {
        if (type.isAnonymousClass() || type.getName().endsWith("package-info")) {
            return false;
        }
        return type.getModifiers().contains(JavaModifier.PUBLIC)
                && type.getEnclosingClass().map(RuntimeArtifacts::isPublicType).orElse(true);
    }

    private static boolean isRuntimeArtifact(URI uri) {
        var matcher = LOCATION.matcher(uri.toString());
        if (!matcher.find()) {
            return false;
        }
        var artifact = matcher.group("jar") != null ? matcher.group("jar") : matcher.group("dir");
        return ARTIFACTS.contains(artifact);
    }
}
