package be.appify.prefab.thymeleaf;

import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Serves the static files of the theme at {@value PrefabThemes#URL_PREFIX}. Spring Boot publishes only the standard
 * static locations, not resources beneath {@code META-INF}, so the handler lists exactly three locations and nothing
 * else of the classpath is reachable: the application's {@code static/prefab/theme/}, the selected theme's
 * {@code static/} and Prefab's own stylesheets. The first location that has the file wins, so an application can replace
 * a single stylesheet or image of a theme.
 */
class PrefabThemeResources implements WebMvcConfigurer {
    private final PrefabThemes theme;

    PrefabThemeResources(PrefabThemes theme) {
        this.theme = theme;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler(PrefabThemes.URL_PREFIX + "**")
                .addResourceLocations(theme.staticLocations().toArray(String[]::new));
    }
}
