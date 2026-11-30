package be.appify.prefab.thymeleaf;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.ui.Model;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The web objects a form submission works with, bundled so that a generated handler passes one argument.
 *
 * @param request  the submitted request
 * @param response the response, whose status tells that a form was rejected
 * @param model    the model of the screen that is shown when the form is not accepted
 * @param redirect the flash scope of the screen that is shown when it is accepted
 */
public record FormExchange(
        HttpServletRequest request,
        HttpServletResponse response,
        Model model,
        RedirectAttributes redirect
) {
}
