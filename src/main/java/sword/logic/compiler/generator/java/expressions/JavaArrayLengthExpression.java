package sword.logic.compiler.generator.java.expressions;

import sword.collections.ImmutableSet;
import sword.logic.compiler.generator.Formatter;
import sword.logic.compiler.generator.java.entities.JavaImportableReference;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;

public final class JavaArrayLengthExpression implements JavaExpression {
    private final JavaExpression mArray;

    public JavaArrayLengthExpression(JavaExpression array) {
        ensureNonNull(array);
        mArray = array;
    }

    @Override
    public String getText(ImmutableSet<JavaImportableReference> importedClassReferences, Formatter formatter) {
        return mArray.getText(importedClassReferences, formatter) + ".size()";
    }
}
