package be.appify.prefab.thymeleaf;

import java.util.List;

/**
 * Implemented by the generated screen controller of an aggregate that other aggregates refer to, so that a form can
 * offer its instances as the choices of a reference without any form knowing the other aggregate's service. The
 * generated implementation carries the access rule of the aggregate's list and calls its generated service, so a
 * picker shows what the current user may list in the current tenant, and nothing else.
 */
public interface ReferenceChoiceProvider {

    /**
     * The aggregate whose instances the provider offers.
     *
     * @return the fully qualified name of the aggregate
     */
    String targetType();

    /**
     * Lists the first instances of the aggregate, in the order of its list.
     *
     * @param limit the most choices to return
     * @return the choices, each labelled with the aggregate's display value
     */
    List<FormOption> choices(int limit);
}
