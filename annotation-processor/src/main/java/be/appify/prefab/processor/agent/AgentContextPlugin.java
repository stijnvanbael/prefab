package be.appify.prefab.processor.agent;

import be.appify.prefab.processor.PolymorphicAggregateManifest;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.PrefabPlugin;
import java.util.List;

/**
 * Writes a compact Markdown summary of the Prefab features and generated surface of the project being compiled, so
 * that AI agents do not have to read generic documentation or browse {@code target/generated-sources}.
 *
 * <p>The file is written to {@code target/prefab/agent-context.md} (or {@code target/prefab/agent-context-test.md}
 * when compiling test sources). Disable it with the compiler option
 * {@code -Aprefab.plugin.agentcontext.enabled=false}.
 */
public class AgentContextPlugin implements PrefabPlugin {
    /** Directory below {@code target/} that receives the file. */
    public static final String OUTPUT_DIRECTORY = TargetReportFile.OUTPUT_DIRECTORY;
    /** File name written when compiling main sources. */
    public static final String MAIN_FILE_NAME = "agent-context.md";
    /** File name written when compiling test sources. */
    public static final String TEST_FILE_NAME = "agent-context-test.md";

    private PrefabContext context;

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
        var markdown = new AgentContextRenderer(context).render(manifests, polymorphicManifests);
        TargetReportFile.write(context, "agent-context", markdown);
    }
}
