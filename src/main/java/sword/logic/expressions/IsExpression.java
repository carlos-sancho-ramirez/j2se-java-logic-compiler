package sword.logic.expressions;

import sword.collections.ImmutableSet;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;
import static sword.logic.compiler.PreconditionUtils.ensureValidArguments;
import static sword.logic.statements.TypeDefinitionStatement.validTypeName;

public final class IsExpression implements Expression {
    private final Expression mLeft;
    private final String mTypeReference;

    public IsExpression(Expression left, String typeReference) {
        ensureNonNull(left);
        ensureValidArguments(validTypeName(typeReference));
        mLeft = left;
        mTypeReference = typeReference;
    }

    public Expression getLeft() {
        return mLeft;
    }

    public String getTypeReference() {
        return mTypeReference;
    }

    @Override
    public ImmutableSet<String> dependencies() {
        return mLeft.dependencies();
    }

    @Override
    public boolean isIndependent() {
        return mLeft.isIndependent();
    }
}
