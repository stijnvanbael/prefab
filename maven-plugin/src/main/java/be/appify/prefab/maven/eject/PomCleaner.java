package be.appify.prefab.maven.eject;

import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes the Prefab annotation processors from the text of a {@code pom.xml}, as dependencies and as entries of the
 * {@code annotationProcessorPaths} of the compiler plugin.
 *
 * <p>The edit works on the text, not on a parsed model, so comments, indentation and everything else in the pom stay as
 * they are. Entries in {@code dependencyManagement} are left alone: they only manage a version, and a project may
 * share them with modules that still use the processor.
 */
final class PomCleaner {
    /** The artifacts that generate code: the Prefab processor, and the one that generates Avro classes. */
    static final List<String> PROCESSORS = List.of("prefab-annotation-processor", "prefab-avro-processor");

    private static final String GROUP_ID = "be.appify.prefab";
    private static final Pattern MANAGEMENT = Pattern.compile("<dependencyManagement>.*?</dependencyManagement>",
            Pattern.DOTALL);
    private static final Pattern ENTRY = Pattern.compile(
            "[ \\t]*<(dependency|path)>(?:(?!</\\1>).)*?</\\1>[ \\t]*(?:\\R|$)", Pattern.DOTALL);

    private PomCleaner() {
    }

    /**
     * Removes the processors from a pom.
     *
     * @param pom the text of the pom
     * @return the edited pom
     */
    static String withoutProcessors(String pom) {
        var managed = MANAGEMENT.matcher(pom).results().toList();
        return ENTRY.matcher(pom).replaceAll(match -> isProcessor(match.group()) && !within(managed, match)
                ? ""
                : Matcher.quoteReplacement(match.group()));
    }

    /**
     * Whether a pom still names a processor outside {@code dependencyManagement}.
     *
     * @param pom the text of the pom
     * @return true when {@link #withoutProcessors} would change it
     */
    static boolean declaresProcessor(String pom) {
        return !withoutProcessors(pom).equals(pom);
    }

    private static boolean within(List<MatchResult> managed, MatchResult entry) {
        return managed.stream().anyMatch(block -> block.start() <= entry.start() && entry.end() <= block.end());
    }

    private static boolean isProcessor(String entry) {
        return entry.contains("<groupId>" + GROUP_ID + "</groupId>")
                && PROCESSORS.stream().anyMatch(artifact -> entry.contains("<artifactId>" + artifact + "</artifactId>"));
    }
}
