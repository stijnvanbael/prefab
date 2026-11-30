package be.appify.prefab.processor.thymeleaf;

import be.appify.prefab.core.domain.Binary;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.thymeleaf.FieldType;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Date;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.ElementKind;

/** Decides how a field of a result is presented, from its Java type alone. */
final class FieldClassification {
    private static final Set<String> NUMBERS = Set.of(
            Byte.class.getName(), Short.class.getName(), Integer.class.getName(), Long.class.getName(),
            Float.class.getName(), Double.class.getName(), BigDecimal.class.getName(), BigInteger.class.getName());
    private static final Set<String> TEXTS = Set.of(
            String.class.getName(), CharSequence.class.getName(), Character.class.getName(),
            UUID.class.getName());

    private final ProcessingEnvironment environment;

    FieldClassification(ProcessingEnvironment environment) {
        this.environment = environment;
    }

    FieldType typeOf(TypeName type) {
        if (type.isPrimitive()) {
            return primitive(type);
        }
        var raw = rawName(type);
        if (raw.equals(Boolean.class.getName())) {
            return FieldType.BOOLEAN;
        }
        if (NUMBERS.contains(raw)) {
            return FieldType.NUMBER;
        }
        if (TEXTS.contains(raw)) {
            return FieldType.TEXT;
        }
        if (raw.startsWith("java.time.") || raw.equals(Date.class.getName())) {
            return FieldType.DATE_TIME;
        }
        if (raw.equals(Reference.class.getName())) {
            return FieldType.REFERENCE;
        }
        if (raw.equals(Binary.class.getName())) {
            return FieldType.BINARY;
        }
        return isEnum(raw) ? FieldType.ENUM : FieldType.OBJECT;
    }

    /** The aggregate a {@code Reference<T>} points at. */
    Optional<ClassName> referenceTarget(TypeName type) {
        return type instanceof ParameterizedTypeName parameterized
                && parameterized.typeArguments().size() == 1
                && parameterized.typeArguments().getFirst() instanceof ClassName target
                ? Optional.of(target) : Optional.empty();
    }

    boolean isEnum(TypeName type) {
        return isEnum(rawName(type));
    }

    private boolean isEnum(String qualifiedName) {
        var element = environment.getElementUtils().getTypeElement(qualifiedName);
        return element != null && element.getKind() == ElementKind.ENUM;
    }

    private static FieldType primitive(TypeName type) {
        return type.equals(TypeName.BOOLEAN) ? FieldType.BOOLEAN
                : type.equals(TypeName.CHAR) ? FieldType.TEXT : FieldType.NUMBER;
    }

    private static String rawName(TypeName type) {
        return switch (type) {
            case ClassName className -> className.canonicalName();
            case ParameterizedTypeName parameterized -> parameterized.rawType().canonicalName();
            default -> type.toString();
        };
    }
}
