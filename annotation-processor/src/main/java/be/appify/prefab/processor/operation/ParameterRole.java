package be.appify.prefab.processor.operation;

import be.appify.prefab.core.api.PrefabApi;

/** The role a parameter of a generated service method plays, so a frontend knows where to take its value from. */
@PrefabApi
public enum ParameterRole {
    /** The id of the aggregate the operation applies to. */
    ID,
    /** The id of the parent aggregate of a child aggregate. */
    PARENT_ID,
    /** A further key identifying the aggregate or a related one (a REST path variable of the create or update path). */
    KEY,
    /** The generated request record with the operation's input. */
    REQUEST,
    /** The generated {@code <Aggregate>Query} of a list operation, which carries paging, sorting and filters. */
    QUERY,
    /** A {@code Pageable}, for the list overloads that take paging separately. */
    PAGE,
    /** A single filter value of a list overload that takes filters separately. */
    FILTER,
    /** The authenticated {@code Principal}, for view services. */
    PRINCIPAL
}
