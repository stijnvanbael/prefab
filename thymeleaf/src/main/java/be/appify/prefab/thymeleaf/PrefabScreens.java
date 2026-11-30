package be.appify.prefab.thymeleaf;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.stereotype.Controller;

/**
 * Marks a generated screen controller of the Thymeleaf frontend. It is a Spring MVC {@link Controller}; the marker lets
 * {@link ScreenExceptionHandler} render errors as HTML screens for these controllers only and leave REST controllers
 * alone.
 */
@Documented
@Controller
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface PrefabScreens {
}
