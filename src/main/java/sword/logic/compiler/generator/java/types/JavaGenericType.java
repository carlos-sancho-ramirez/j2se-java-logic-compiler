package sword.logic.compiler.generator.java.types;

import sword.collections.ImmutableSet;
import sword.logic.compiler.generator.java.entities.JavaImportableReference;

import static sword.logic.compiler.PreconditionUtils.ensureValidArguments;

public final class JavaGenericType implements JavaType {
    private final String mName;

    public JavaGenericType(String name) {
        ensureValidArguments(name != null && name.length() > 0);
        mName = name;
    }

    @Override
    public String getTypeText(ImmutableSet<JavaImportableReference> importedClassReferences) {
        return mName;
    }

    @Override
    public String getSignatureType() {
        return "L";
    }
}
