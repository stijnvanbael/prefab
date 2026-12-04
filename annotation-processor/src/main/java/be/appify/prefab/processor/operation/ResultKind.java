package be.appify.prefab.processor.operation;

import be.appify.prefab.core.api.PrefabApi;

/** What an operation answers with. */
@PrefabApi
public enum ResultKind {
    /** The id of a created aggregate. */
    ID,
    /** An aggregate; {@link Result#optional()} means that empty is "not found". */
    AGGREGATE,
    /** A view of an aggregate; {@link Result#optional()} means that empty is "not found". */
    VIEW,
    /** A page of aggregates or views. */
    PAGE,
    /** The content of a binary field. */
    BINARY,
    /** A stream of events or values. */
    STREAM,
    /** A page of distinct values of a field. */
    AUTOCOMPLETE,
    /** The command was accepted and is handled asynchronously. */
    ACCEPTED,
    /** Nothing. */
    NONE
}
