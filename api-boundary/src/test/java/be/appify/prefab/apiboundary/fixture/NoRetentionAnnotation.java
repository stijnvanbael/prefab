package be.appify.prefab.apiboundary.fixture;

import java.lang.annotation.Target;

/** An API annotation that relies on the default retention. */
@Target({})
public @interface NoRetentionAnnotation {
}
