package be.appify.prefab.thymeleaf;

import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** A page that an application writes by hand: it uses the shared layout and adds itself to the navigation. */
@Controller
class ReportsPage implements NavigationContributor {

    @GetMapping("/ui/reports")
    String reports() {
        return "prefab/pages/reports";
    }

    @Override
    public List<NavigationEntry> entries() {
        return List.of(NavigationEntry.of("reports", "Reports", "/ui/reports").inGroup("Insight"));
    }
}
