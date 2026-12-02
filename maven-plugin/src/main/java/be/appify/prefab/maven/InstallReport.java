package be.appify.prefab.maven;

import java.util.List;

/**
 * What an installation did, as project-relative paths.
 *
 * @param version   Prefab version of the installed guidance
 * @param written   files created or changed
 * @param unchanged files that already had the right content
 * @param removed   files of an earlier installation that this version no longer ships
 * @param skipped   files left alone, each with the reason
 */
public record InstallReport(
        String version,
        List<String> written,
        List<String> unchanged,
        List<String> removed,
        List<String> skipped
) {
    /**
     * Creates a report.
     *
     * @param version   Prefab version of the installed guidance
     * @param written   files created or changed
     * @param unchanged files that already had the right content
     * @param removed   files of an earlier installation that this version no longer ships
     * @param skipped   files left alone, each with the reason
     */
    public InstallReport {
        written = List.copyOf(written);
        unchanged = List.copyOf(unchanged);
        removed = List.copyOf(removed);
        skipped = List.copyOf(skipped);
    }
}
