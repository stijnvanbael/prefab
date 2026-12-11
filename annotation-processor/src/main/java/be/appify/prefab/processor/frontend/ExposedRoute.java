package be.appify.prefab.processor.frontend;

import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.processor.operation.Operation;

/**
 * Where a frontend makes one operation reachable from outside, such as an HTTP endpoint. The security report lists it
 * next to the operation's access rule.
 *
 * @param operation the exposed operation
 * @param method    the protocol method, such as {@code GET}
 * @param path      the route, such as {@code /orders/{id}}
 */
@PrefabApi
public record ExposedRoute(Operation operation, String method, String path) {
}
