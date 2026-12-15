package be.appify.prefab.maven.eject;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Copies the files of one directory tree into another without ever replacing a file that is already there.
 *
 * <p>A file with the same content is not a conflict, which is what makes an ejection repeatable. A file with other
 * content stays as it is: it is a manual override, or it was changed after it was ejected.
 */
final class FileEjector {
    private final EjectLayout layout;
    private final boolean dryRun;

    FileEjector(EjectLayout layout, boolean dryRun) {
        this.layout = layout;
        this.dryRun = dryRun;
    }

    /**
     * Copies the files of a tree that match a filter.
     *
     * @param from           the directory to copy from; nothing happens when it does not exist
     * @param to             the directory to copy to
     * @param include        selects the files to copy by their path relative to {@code from}
     * @param removeOriginal whether to delete the copied files from {@code from}, so a build does not see them twice
     * @return what happened to each file
     */
    List<Change> copy(Path from, Path to, Predicate<Path> include, boolean removeOriginal) {
        if (!Files.isDirectory(from)) {
            return List.of();
        }
        var changes = new ArrayList<Change>();
        for (var file : files(from)) {
            var relative = from.relativize(file);
            if (include.test(relative)) {
                changes.add(copyFile(file, to.resolve(relative), removeOriginal));
            }
        }
        return changes;
    }

    private Change copyFile(Path file, Path target, boolean removeOriginal) {
        var kind = classify(file, target);
        if (kind == Change.Kind.COPIED && !dryRun) {
            write(file, target);
        }
        if (removeOriginal && !dryRun) {
            delete(file);
        }
        return new Change(kind, layout.relative(target));
    }

    private static Change.Kind classify(Path file, Path target) {
        if (!Files.exists(target)) {
            return Change.Kind.COPIED;
        }
        return sameContent(file, target) ? Change.Kind.UNCHANGED : Change.Kind.KEPT;
    }

    private static boolean sameContent(Path file, Path target) {
        try {
            return Files.mismatch(file, target) == -1;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot compare " + file + " with " + target, e);
        }
    }

    private static void write(Path file, Path target) {
        try {
            Files.createDirectories(target.getParent());
            Files.copy(file, target);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot copy " + file + " to " + target, e);
        }
    }

    private static void delete(Path file) {
        try {
            Files.delete(file);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot delete " + file, e);
        }
    }

    private static List<Path> files(Path directory) {
        try (Stream<Path> walk = Files.walk(directory)) {
            return walk.filter(Files::isRegularFile).sorted(Comparator.naturalOrder()).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + directory, e);
        }
    }
}
