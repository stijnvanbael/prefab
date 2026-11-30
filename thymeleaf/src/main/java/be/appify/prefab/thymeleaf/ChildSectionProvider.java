package be.appify.prefab.thymeleaf;

import java.util.Optional;

/**
 * Implemented by the generated screen controller of a child aggregate, so that the detail screen of its parent can
 * list the children and link to them without the parent's controller knowing its children.
 */
public interface ChildSectionProvider {

    /**
     * The aggregate whose detail screen lists the children.
     *
     * @return the fully qualified name of the parent aggregate
     */
    String parentType();

    /**
     * Lists the first children of a parent. The generated implementation is subject to the access rule of the child
     * list, and calls the child's generated service scoped to the parent.
     *
     * @param parentId the id of the parent
     * @return the section; empty when there is nothing to show
     */
    Optional<ChildSection> section(String parentId);
}
