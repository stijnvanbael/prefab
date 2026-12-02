package be.appify.prefab.spike.frontend;

import be.appify.prefab.core.annotations.OutputTarget;
import be.appify.prefab.processor.AggregateManifest;
import be.appify.prefab.processor.OutputTargetFileOutput;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.PrefabPlugin;
import be.appify.prefab.processor.rest.ControllerUtil;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import java.util.List;
import java.util.Optional;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import static org.apache.commons.text.WordUtils.capitalize;

/**
 * A minimal second frontend: an in-process "tools" adapter per aggregate, shaped like the MCP tools of TASK-127 but
 * without a protocol dependency. It uses only {@link AggregateOperations} and the generated service, never the REST
 * writers, which is the point of the prototype.
 */
public class ToolsFrontendPlugin implements PrefabPlugin {

    /** The id applications use to select this frontend. */
    public static final String ID = "tools";

    private static final FrontendSelection SELECTION =
            new FrontendSelection(ID, FrontendSelection.DefaultPolicy.EXPLICIT);
    private static final ClassName PRE_AUTHORIZE =
            ClassName.get("org.springframework.security.access.prepost", "PreAuthorize");

    private PrefabContext context;

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
    }

    @Override
    public void writeAdditionalFiles(List<AggregateManifest> manifests) {
        var output = new OutputTargetFileOutput(context, "infrastructure.tools", OutputTarget.MAIN);
        manifests.forEach(manifest -> {
            var aggregateFrontends = AggregateOperations.declaredFrontends(manifest.element());
            var exposed = AggregateOperations.of(manifest).stream()
                    .filter(operation -> SELECTION.exposes(operation.traits(), aggregateFrontends))
                    .toList();
            if (!exposed.isEmpty()) {
                output.setOriginatingElements((TypeElement) manifest.element());
                output.writeFile(manifest.packageName(), manifest.simpleName() + "Tools", toolsType(manifest, exposed));
            }
        });
    }

    private static TypeSpec toolsType(AggregateManifest manifest, List<AggregateOperation> operations) {
        var service = ClassName.get(manifest.packageName() + ".application", manifest.simpleName() + "Service");
        var type = TypeSpec.classBuilder(manifest.simpleName() + "Tools")
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(Component.class)
                .addJavadoc("Tools frontend for {@code $L}; every tool delegates to {@link $T}.\n",
                        manifest.simpleName(), service)
                .addField(service, "service", Modifier.PRIVATE, Modifier.FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PUBLIC)
                        .addParameter(service, "service")
                        .addStatement("this.service = service")
                        .build());
        operations.forEach(operation -> type.addMethod(tool(manifest, operation)));
        return type.build();
    }

    private static MethodSpec tool(AggregateManifest manifest, AggregateOperation operation) {
        var aggregate = manifest.type().asTypeName();
        var name = manifest.simpleName();
        var method = switch (operation) {
            case AggregateOperation.Create create -> withRequest(
                    MethodSpec.methodBuilder("create" + name).returns(String.class), create.request())
                    .addStatement("return service.create($L)", create.request().isPresent() ? "request" : "");
            case AggregateOperation.GetById ignored -> MethodSpec.methodBuilder("get" + name)
                    .returns(optionalOf(aggregate))
                    .addParameter(String.class, "id")
                    .addStatement("return service.getById(id)");
            case AggregateOperation.GetList getList -> MethodSpec.methodBuilder("list" + capitalize(manifest.plural()))
                    .returns(ParameterizedTypeName.get(ClassName.get(Page.class), aggregate))
                    .addParameter(getList.query(), "query")
                    .addStatement("return service.getList(query)");
            case AggregateOperation.Update update -> withRequest(
                    MethodSpec.methodBuilder(update.serviceMethod() + name)
                            .returns(optionalOf(aggregate))
                            .addParameter(String.class, "id"),
                    update.request())
                    .addStatement("return service.$N(id$L)", update.serviceMethod(),
                            update.request().isPresent() ? ", request" : "");
            case AggregateOperation.Delete ignored -> MethodSpec.methodBuilder("delete" + name)
                    .addParameter(String.class, "id")
                    .addStatement("service.delete(id)");
        };
        method.addModifiers(Modifier.PUBLIC).addJavadoc("$L.\n", operation.describe(name));
        if (ControllerUtil.SECURITY_INCLUDED) {
            method.addAnnotation(AnnotationSpec.builder(PRE_AUTHORIZE)
                    .addMember("value", "$S", operation.traits().access().expression())
                    .build());
        }
        return method.build();
    }

    private static MethodSpec.Builder withRequest(MethodSpec.Builder method, Optional<ClassName> request) {
        request.ifPresent(type -> method.addParameter(type, "request"));
        return method;
    }

    private static TypeName optionalOf(TypeName type) {
        return ParameterizedTypeName.get(ClassName.get(Optional.class), type);
    }
}
