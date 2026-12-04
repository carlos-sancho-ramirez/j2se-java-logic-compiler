package sword.logic.compiler.generator.java.expressions;

import sword.collections.ImmutableList;
import sword.collections.ImmutableSet;
import sword.logic.compiler.generator.Formatter;
import sword.logic.compiler.generator.java.entities.JavaImportableReference;
import sword.logic.compiler.generator.java.statements.JavaStatement;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;
import static sword.logic.compiler.PreconditionUtils.ensureValidArguments;

public final class JavaComplexLambdaExpression implements JavaExpression {
    private final ImmutableList<String> mParamNames;
    private final ImmutableList<JavaStatement> mBody;

    public JavaComplexLambdaExpression(ImmutableList<String> paramNames, ImmutableList<JavaStatement> body) {
        ensureNonNull(paramNames, body);
        ensureValidArguments(!paramNames.isEmpty());
        mParamNames = paramNames;
        mBody = body;
    }

    @Override
    public String getText(ImmutableSet<JavaImportableReference> importedClassReferences, Formatter formatter) {
        final Formatter bodyFormatter = formatter.increaseIndentation();
        return ((mParamNames.size() == 1)? mParamNames.valueAt(0) : "(" + mParamNames.reduce((a, b) -> a + ", " + b) + ")") +
                " -> {\n" + mBody.map(st -> st.getText(importedClassReferences, bodyFormatter) + "\n").reduce((a, b) -> a + b) + formatter.getIndentation() + "}";
    }
}
