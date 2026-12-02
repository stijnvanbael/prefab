package be.appify.prefab.apiboundary.fixture;

import java.util.function.Supplier;

/** An API type that leaks an internal type only through a type argument and a type-parameter bound. */
public abstract class GenericLeak<B extends InternalHelper> implements Supplier<InternalHelper> {
}
