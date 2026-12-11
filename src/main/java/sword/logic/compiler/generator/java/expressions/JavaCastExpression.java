package sword.logic.compiler.generator.java.expressions;

import sword.collections.ImmutableSet;
import sword.logic.compiler.generator.Formatter;
import sword.logic.compiler.generator.java.entities.JavaClassReference;
import sword.logic.compiler.generator.java.entities.JavaImportableReference;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;

public final class JavaCastExpression implements JavaAssignableExpression {
    private final JavaExpression mExpression;
    private final JavaClassReference mNewType;

    public JavaCastExpression(JavaExpression expression, JavaClassReference newType) {
        ensureNonNull(expression, newType);
        mExpression = expression;
        mNewType = newType;
    }

    @Override
    public String getText(ImmutableSet<JavaImportableReference> importedClassReferences, Formatter formatter) {
        return "(" + mNewType.getTypeText(importedClassReferences) + ") " + mExpression.getText(importedClassReferences, formatter);
    }
}
