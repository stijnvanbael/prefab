package be.appify.prefab.processor.rest;

import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.ParameterSpec;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.web.multipart.MultipartFile;

/**
 * Writes the arguments with which a generated test client builds a request record from its own parameters.
 *
 * <p>A REST test client takes the {@link MultipartFile} a controller receives, while the request record holds the
 * transport-neutral upload, so the file is adapted on the way in.
 */
public final class TestClientArguments {
    private static final ClassName MULTIPART_FILE = ClassName.get(MultipartFile.class);

    private TestClientArguments() {
        // Utility class
    }

    /**
     * Writes the argument that passes the given test client parameter on to a request record.
     *
     * <p>The generated code refers to {@code TestUtil} by its simple name: a client with a multipart parameter
     * always uses it to send that part, so the import is present.
     *
     * @param parameter the test client parameter
     * @return the argument expression
     */
    public static String of(ParameterSpec parameter) {
        return parameter.type().equals(MULTIPART_FILE)
                ? "TestUtil.upload(%s)".formatted(parameter.name())
                : parameter.name();
    }

    /**
     * Writes the comma separated arguments that pass the given test client parameters on to a request record.
     *
     * @param parameters the test client parameters
     * @return the argument list
     */
    public static String of(List<ParameterSpec> parameters) {
        return parameters.stream().map(TestClientArguments::of).collect(Collectors.joining(", "));
    }
}
