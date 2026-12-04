package sword.logic.compiler.generator.java.expressions;

import sword.collections.ImmutableSet;
import sword.logic.compiler.generator.Formatter;
import sword.logic.compiler.generator.java.entities.JavaImportableReference;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;

public final class JavaMultiplicationExpression implements JavaExpression {
    private final JavaExpression mLeft;
    private final JavaExpression mRight;

    public JavaMultiplicationExpression(JavaExpression left, JavaExpression right) {
        ensureNonNull(left, right);
        mLeft = left;
        mRight = right;
    }

    private static boolean requiresParentheses(JavaExpression exp) {
        return exp instanceof JavaAdditionExpression ||
                exp instanceof JavaSubtractionExpression;
    }

    static String composeText(ImmutableSet<JavaImportableReference> importedClassReferences, Formatter formatter, JavaExpression left, JavaExpression right, String operator) {
        final String leftText = left.getText(importedClassReferences, formatter);
        final String rightText = right.getText(importedClassReferences, formatter);
        return (requiresParentheses(left)? "(" + leftText + ") " : leftText + " ") + operator +
                (requiresParentheses(right)? " (" + rightText + ")" : " " + rightText);
    }

    @Override
    public String getText(ImmutableSet<JavaImportableReference> importedClassReferences, Formatter formatter) {
        return composeText(importedClassReferences, formatter, mLeft, mRight, "*");
    }
}
