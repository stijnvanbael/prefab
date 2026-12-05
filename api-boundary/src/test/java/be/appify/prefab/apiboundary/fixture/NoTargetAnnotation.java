package be.appify.prefab.apiboundary.fixture;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** An API annotation that compiles on any declaration, because it has no {@code @Target}. */
@Retention(RetentionPolicy.SOURCE)
public @interface NoTargetAnnotation {
}
