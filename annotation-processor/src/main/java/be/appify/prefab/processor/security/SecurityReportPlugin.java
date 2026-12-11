package be.appify.prefab.processor.security;

import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.PrefabPlugin;
import be.appify.prefab.processor.agent.TargetReportFile;
import be.appify.prefab.processor.operation.AggregateOperations;
import java.util.List;
import java.util.stream.Stream;

/**
 * Writes a deterministic report of every generated aggregate operation: its HTTP method and path (when a frontend
 * reports one), its access rule and the frontends that expose it. Operations that anyone can call without
 * authenticating are marked, so a reviewer sees which endpoints are public and whether each one is declared with
 * {@code @Security(publicAccess = true)}.
 *
 * <p>The file is written to {@code target/prefab/security-report.md} (or {@code target/prefab/security-report-test.md}
 * when compiling test sources). Disable it with the compiler option
 * {@code -Aprefab.plugin.securityreport.enabled=false}.
 */
public class SecurityReportPlugin implements PrefabPlugin {
    private PrefabContext context;

    /** Creates the plugin. */
    public SecurityReportPlugin() {
    }

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
    }

    @Override
    public void writeGlobalFiles(
            List<AggregateManifest> manifests,
            List<PolymorphicAggregateManifest> polymorphicManifests
    ) {
        if (manifests.isEmpty() && polymorphicManifests.isEmpty()) {
            return;
        }
        var operations = Stream.concat(
                manifests.stream().map(AggregateOperations::of),
                polymorphicManifests.stream().map(AggregateOperations::of)).toList();
        TargetReportFile.write(context, "security-report", new SecurityReportRenderer(context).render(operations));
    }
}
