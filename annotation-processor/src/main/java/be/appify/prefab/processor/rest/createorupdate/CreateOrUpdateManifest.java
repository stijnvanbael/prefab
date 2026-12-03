package be.appify.prefab.processor.rest.createorupdate;

import be.appify.prefab.processor.rest.update.UpdateManifest;
import javax.lang.model.element.ExecutableElement;

/**
 * Pairs a {@code @Create} constructor with its explicitly named {@code @Update} method.
 *
 * @param createConstructor the {@code @Create}-annotated constructor
 * @param updateManifest    the matched {@code @Update} method descriptor
 * @param lookupVariable    the constructor parameter used to look up an existing aggregate
 */
public record CreateOrUpdateManifest(
        ExecutableElement createConstructor,
        UpdateManifest updateManifest,
        String lookupVariable
) {
}
