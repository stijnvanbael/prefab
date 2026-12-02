/**
 * The markers that assign every public type of a published Prefab artifact to a compatibility tier: API,
 * generated-code support, incubating or internal.
 *
 * <p>Markers go on a package ({@code package-info.java}) when all its types share a tier, and on individual types
 * otherwise. A type's own marker wins over its package's marker.</p>
 */
@PrefabApi
package be.appify.prefab.core.api;

