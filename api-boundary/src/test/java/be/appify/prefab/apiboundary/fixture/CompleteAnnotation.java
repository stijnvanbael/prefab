package be.appify.prefab.apiboundary.fixture;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** An API annotation with an explicit target and retention. */
@Target({})
@Retention(RetentionPolicy.SOURCE)
public @interface CompleteAnnotation {
}
