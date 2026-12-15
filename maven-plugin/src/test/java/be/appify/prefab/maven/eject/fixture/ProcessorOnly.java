package be.appify.prefab.maven.eject.fixture;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Stands for an annotation that only the annotation processor reads. */
@Retention(RetentionPolicy.SOURCE)
public @interface ProcessorOnly {
    Mode mode() default Mode.FIRST;

    /** An enum that annotation arguments use. */
    enum Mode { FIRST, SECOND }
}
