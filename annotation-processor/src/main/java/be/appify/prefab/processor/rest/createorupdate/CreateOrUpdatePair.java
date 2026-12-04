package be.appify.prefab.processor.rest.createorupdate;

import be.appify.prefab.processor.rest.update.UpdateBinding;
import javax.lang.model.element.ExecutableElement;

record CreateOrUpdatePair(ExecutableElement createConstructor, UpdateBinding update, String lookupVariable) {
}
