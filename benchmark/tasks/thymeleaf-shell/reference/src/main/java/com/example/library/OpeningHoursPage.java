package com.example.library;

import be.appify.prefab.thymeleaf.NavigationContributor;
import be.appify.prefab.thymeleaf.NavigationEntry;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class OpeningHoursPage implements NavigationContributor {

    @GetMapping("/ui/opening-hours")
    String openingHours() {
        return "prefab/pages/opening-hours";
    }

    @Override
    public List<NavigationEntry> entries() {
        return List.of(NavigationEntry.of("opening-hours", "Opening hours", "/ui/opening-hours"));
    }
}
