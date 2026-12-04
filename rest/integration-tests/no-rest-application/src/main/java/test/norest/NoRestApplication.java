package test.norest;

import be.appify.prefab.core.spring.EnablePrefab;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import test.norest.application.CreateItemRequest;
import test.norest.application.ItemService;

@SpringBootApplication
@EnablePrefab
public class NoRestApplication {
    public static void main(String[] args) {
        try (var context = SpringApplication.run(NoRestApplication.class, args)) {
            for (var forbidden : new String[] {
                    "org.springframework.http.HttpStatus",
                    "org.springframework.web.servlet.DispatcherServlet",
                    "jakarta.servlet.Servlet",
                    "io.swagger.v3.oas.annotations.media.Schema",
                    "be.appify.prefab.rest.PrefabRestAutoConfiguration",
                    "test.norest.infrastructure.http.ItemController",
                    "test.norest.infrastructure.http.ItemResponse"
            }) {
                if (context.getClassLoader().getResource(forbidden.replace('.', '/') + ".class") != null) {
                    throw new IllegalStateException("Unexpected REST dependency: " + forbidden);
                }
            }
            var service = context.getBean(ItemService.class);
            var id = service.create(new CreateItemRequest("persisted"));
            var item = service.getById(id).orElseThrow();
            if (!item.name().equals("persisted")) {
                throw new IllegalStateException("Generated service did not read the persisted item");
            }
            System.out.println("NO_REST_APPLICATION_OK");
        }
    }
}
