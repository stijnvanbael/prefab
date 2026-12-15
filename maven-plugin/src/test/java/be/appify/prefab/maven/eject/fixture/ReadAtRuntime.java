package be.appify.prefab.maven.eject.fixture;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Stands for an annotation that the Prefab runtime reads by reflection. */
@Retention(RetentionPolicy.RUNTIME)
public @interface ReadAtRuntime {
}
