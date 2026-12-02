package be.appify.prefab.maven;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rewrites relative Markdown links so they keep working after a file moves from the Prefab repository into an
 * application project.
 *
 * <p>Only links to files the bundle contains are rewritten. A link to anything else stays as written.
 */
final class LinkRebaser {
    private static final Pattern LINK = Pattern.compile("\\]\\(([^)\\s]+)\\)");
    private static final Pattern SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*:.*");

    private final GuidanceBundle bundle;
    private final UnaryOperator<String> installPath;

    LinkRebaser(GuidanceBundle bundle, UnaryOperator<String> installPath) {
        this.bundle = bundle;
        this.installPath = installPath;
    }

    /**
     * Rewrites the relative links of a document.
     *
     * @param markdown    the document
     * @param source      repository path of the document
     * @param destination project path the document will be written to
     * @return the document with links that resolve from the destination
     */
    String rebase(String markdown, String source, String destination) {
        return LINK.matcher(markdown).replaceAll(match -> {
            var target = match.group(1);
            return Matcher.quoteReplacement("](" + rebaseTarget(target, source, destination) + ")");
        });
    }

    private String rebaseTarget(String target, String source, String destination) {
        if (target.startsWith("#") || target.startsWith("/") || SCHEME.matcher(target).matches()) {
            return target;
        }
        var fragmentStart = target.indexOf('#');
        var path = fragmentStart < 0 ? target : target.substring(0, fragmentStart);
        var fragment = fragmentStart < 0 ? "" : target.substring(fragmentStart);
        var resolved = resolve(directory(source), path);
        if (resolved == null || !bundle.contains(resolved)) {
            return target;
        }
        return relativize(directory(destination), installPath.apply(resolved)) + fragment;
    }

    private static List<String> directory(String file) {
        var segments = new ArrayList<>(List.of(file.split("/")));
        segments.removeLast();
        return segments;
    }

    /** Resolves a relative path against a directory; {@code null} when it leaves the repository root. */
    private static String resolve(List<String> directory, String relative) {
        var segments = new ArrayList<>(directory);
        for (var segment : relative.split("/")) {
            if (segment.equals("..")) {
                if (segments.isEmpty()) {
                    return null;
                }
                segments.removeLast();
            } else if (!segment.isEmpty() && !segment.equals(".")) {
                segments.add(segment);
            }
        }
        return String.join("/", segments);
    }

    private static String relativize(List<String> fromDirectory, String to) {
        var target = List.of(to.split("/"));
        var common = 0;
        while (common < fromDirectory.size() && common < target.size() - 1
                && fromDirectory.get(common).equals(target.get(common))) {
            common++;
        }
        var parts = new ArrayList<String>();
        for (var i = common; i < fromDirectory.size(); i++) {
            parts.add("..");
        }
        parts.addAll(target.subList(common, target.size()));
        return String.join("/", parts);
    }
}
