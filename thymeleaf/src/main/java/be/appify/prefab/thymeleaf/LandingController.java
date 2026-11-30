package be.appify.prefab.thymeleaf;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves the landing page: where the application starts, with a link to every screen the current user may open. It is
 * mapped to {@code prefab.thymeleaf.home-path}; set {@code prefab.thymeleaf.landing=false} to map an own page there.
 */
@PrefabScreens
public class LandingController {
    private final Navigation navigation;
    private final PrefabThymeleafProperties properties;
    private final ScreenViews views;

    /**
     * Creates the controller.
     *
     * @param navigation the links the page shows
     * @param properties the configured title
     * @param views      resolves the landing template
     */
    public LandingController(Navigation navigation, PrefabThymeleafProperties properties, ScreenViews views) {
        this.navigation = navigation;
        this.properties = properties;
        this.views = views;
    }

    /**
     * Shows the landing page.
     *
     * @param request the request
     * @param model   receives the screen
     * @return the template to render
     */
    @GetMapping("${prefab.thymeleaf.home-path:/ui}")
    public String landing(HttpServletRequest request, Model model) {
        model.addAttribute("screen",
                new LandingScreen(properties.title(), navigation.groups(PrefabShell.pathOf(request))));
        return views.landing();
    }
}
