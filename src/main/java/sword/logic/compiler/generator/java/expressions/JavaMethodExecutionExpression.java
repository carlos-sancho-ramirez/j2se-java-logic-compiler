package sword.logic.compiler.generator.java.expressions;

import sword.collections.ImmutableList;
import sword.collections.ImmutableSet;
import sword.logic.compiler.generator.Formatter;
import sword.logic.compiler.generator.java.entities.JavaImportableReference;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;

public final class JavaMethodExecutionExpression implements JavaExpression {
    private final JavaExpression mInstanceExpression;
    private final String mMethodName;
    private final ImmutableList<JavaExpression> mParameters;

    public JavaMethodExecutionExpression(JavaExpression instanceExpression, String methodName, ImmutableList<JavaExpression> parameters) {
        ensureNonNull(instanceExpression, methodName, parameters);
        mInstanceExpression = instanceExpression;
        mMethodName = methodName;
        mParameters = parameters;
    }

    private static boolean requiresParentheses(JavaExpression exp) {
        return exp instanceof JavaCastExpression;
    }

    @Override
    public String getText(ImmutableSet<JavaImportableReference> importedClassReferences, Formatter formatter) {
        final String instanceText = mInstanceExpression.getText(importedClassReferences, formatter);
        return (requiresParentheses(mInstanceExpression)? "(" + instanceText + ")" : instanceText) + "." + mMethodName + "(" +
                mParameters.map(p -> p.getText(importedClassReferences, formatter)).reduce((a, b) -> a + ", " + b, "") + ")";
    }
}
