package be.appify.prefab.processor;

import be.appify.prefab.processor.frontend.CapturingFrontend;
import be.appify.prefab.processor.frontend.FrontendPlugin;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;

/** Builds processors for frontend tests: every built-in plugin plus capturing frontends. */
final class FrontendTestProcessors {
    private FrontendTestProcessors() {
    }

    static PrefabProcessor with(CapturingFrontend... frontends) {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class, FrontendTestProcessors.class.getClassLoader()).forEach(plugins::add);
        plugins.addAll(List.of(frontends));
        return new PrefabProcessor(plugins);
    }

    static PrefabProcessor withoutRest() {
        var plugins = new ArrayList<PrefabPlugin>();
        ServiceLoader.load(PrefabPlugin.class, FrontendTestProcessors.class.getClassLoader()).forEach(plugins::add);
        plugins.removeIf(plugin -> plugin instanceof FrontendPlugin frontend
                && frontend.id().equals(be.appify.prefab.core.annotations.Frontend.REST));
        return new PrefabProcessor(plugins);
    }
}
