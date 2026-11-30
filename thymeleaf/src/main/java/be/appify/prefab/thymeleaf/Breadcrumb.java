package be.appify.prefab.thymeleaf;

import java.util.Optional;

/**
 * One step of the breadcrumbs.
 *
 * @param label the step's name
 * @param href  where the step leads to; empty for the current page and for a step that has no screen of its own
 */
public record Breadcrumb(String label, Optional<String> href) {
}
