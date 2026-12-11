package sword.logic.compiler.generator.java.expressions;

import sword.collections.ImmutableSet;
import sword.logic.compiler.generator.Formatter;
import sword.logic.compiler.generator.java.entities.JavaImportableReference;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;

public final class JavaInstanceofExpression implements JavaExpression {
    private final JavaExpression mLeft;
    private final String mTypeReference;

    public JavaInstanceofExpression(JavaExpression left, String typeReference) {
        ensureNonNull(left, typeReference);
        mLeft = left;
        mTypeReference = typeReference;
    }

    @Override
    public String getText(ImmutableSet<JavaImportableReference> importedClassReferences, Formatter formatter) {
        return mLeft.getText(importedClassReferences, formatter) + " instanceof " + mTypeReference;
    }
}
