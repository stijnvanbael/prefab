package be.appify.prefab.processor;

import com.google.testing.compile.Compilation;
import java.io.IOException;
import javax.tools.StandardLocation;

final class GeneratedClasses extends ClassLoader {
    private final Compilation compilation;

    GeneratedClasses(Compilation compilation, ClassLoader parent) {
        super(parent);
        this.compilation = compilation;
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        var file = compilation.generatedFile(StandardLocation.CLASS_OUTPUT, name.replace('.', '/') + ".class");
        if (file.isEmpty()) {
            throw new ClassNotFoundException(name);
        }
        try (var input = file.orElseThrow().openInputStream()) {
            var bytes = input.readAllBytes();
            return defineClass(name, bytes, 0, bytes.length);
        } catch (IOException e) {
            throw new ClassNotFoundException("Cannot read generated class " + name, e);
        }
    }
}
