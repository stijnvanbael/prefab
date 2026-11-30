/**
 * The frontend-neutral operation model of an aggregate or view.
 *
 * <p>The annotation processor derives the operations of each aggregate and view once ({@link
 * be.appify.prefab.processor.operation.AggregateOperations}, {@link be.appify.prefab.processor.operation.ViewOperations})
 * and hands them to every frontend (decision-016). The model never carries protocol bindings such as an HTTP method
 * or path: those stay on the operation annotations and are read, through {@link
 * be.appify.prefab.processor.operation.Operation#source()}, only by the frontend they belong to.
 *
 * <p>This package is part of the provisional plugin API of decision-009.
 */
package be.appify.prefab.processor.operation;
