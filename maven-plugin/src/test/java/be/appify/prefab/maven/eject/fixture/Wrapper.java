package be.appify.prefab.maven.eject.fixture;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** An annotation that holds annotations. */
@Retention(RetentionPolicy.CLASS)
public @interface Wrapper {
    ProcessorOnly[] value();
}
