package sword.logic.interpreter.expressions;

import sword.collections.ImmutableMap;
import sword.collections.ImmutableSet;
import sword.collections.Map;
import sword.collections.MutableMap;
import sword.logic.compiler.SemanticErrorException;
import sword.logic.compiler.UnresolvedReferenceException;
import sword.logic.interpreter.Finder;
import sword.logic.interpreter.ImpossibleSituationException;
import sword.logic.interpreter.Keywords;
import sword.logic.interpreter.Token;
import sword.logic.interpreter.UnresolvedTypeReferenceException;
import sword.logic.interpreter.scopes.BuiltInScope;
import sword.logic.interpreter.scopes.Scope;
import sword.logic.interpreter.type.definitions.TypeAliasResolver;
import sword.logic.types.EnumType;
import sword.logic.types.RegisterType;
import sword.logic.types.RegisterUnionType;
import sword.logic.types.Type;
import sword.logic.types.TypeConstants;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;
import static sword.logic.compiler.PreconditionUtils.ensureValidArguments;
import static sword.logic.statements.TypeDefinitionStatement.validTypeName;

public final class IsExpression implements Expression {
    private final Token mOperator;
    private final Expression mLeft;
    private final Token mTypeReference;

    public IsExpression(Token operator, Expression left, Token typeReference) {
        ensureValidArguments(operator.getText().equals(Keywords.IS));
        ensureNonNull(left);
        ensureValidArguments(validTypeName(typeReference.getText()));
        mOperator = operator;
        mLeft = left;
        mTypeReference = typeReference;
    }

    public Expression getLeft() {
        return mLeft;
    }

    public Token getTypeReference() {
        return mTypeReference;
    }

    @Override
    public void findAllFinders(MutableMap<Finder, Scope> outMap, Scope scope) {
        outMap.put(this, scope);
        mLeft.findAllFinders(outMap, scope);
    }

    @Override
    public ImmutableSet<String> dependencies() {
        return mLeft.dependencies();
    }

    @Override
    public Type resolveType(Scope scope, Map<Expression, Type> resolvedExpressions) throws UnresolvedTypeReferenceException, UnresolvedReferenceException, SemanticErrorException {
        final Type rawLeftType = resolvedExpressions.get(mLeft, null);
        if (rawLeftType == null) {
            return null;
        }
        else if (rawLeftType instanceof RegisterUnionType regUnion) {
            final Type targetType = scope.resolveTypeAlias(mTypeReference);
            if (targetType instanceof RegisterType targetRegType) {
                final RegisterType.Definition targetRegDef = targetRegType.getDefinition();
                final int index = regUnion.getRegisters().indexWhere(r -> r.getDefinition() == targetRegDef);
                if (index >= 0) {
                    return BuiltInScope.getInstance().getBooleanType();
                }
                else {
                    throw new SemanticErrorException("Incompatible types", mOperator.getLine(), mOperator.getColumn());
                }
            }
            else {
                throw new SemanticErrorException("Expected register type after operator 'is'", mTypeReference.getLine(), mTypeReference.getColumn());
            }
        }
        else {
            throw new UnsupportedOperationException("Unimplemented");
        }
    }

    @Override
    public Type resolveType(ImmutableMap<String, Type> restrictionMap) {
        throw new UnsupportedOperationException("Unimplemented");
    }

    @Override
    public ImmutableMap<String, Type> restrictionMap(Type resultType, TypeAliasResolver typeAliasResolver, Map<Expression, Type> resolvedExpressions, ImmutableMap<String, Type> restrictionMap) throws ImpossibleSituationException {
        final Type thisType = resolvedExpressions.get(this, null);
        if (thisType == null) {
            return null;
        }
        else {
            if (resultType instanceof EnumType resultEnumType) {
                final RegisterUnionType leftType = (RegisterUnionType) resolvedExpressions.get(mLeft, null);
                final Type targetType;
                try {
                    targetType = typeAliasResolver.resolveTypeAlias(mTypeReference);
                }
                catch (UnresolvedTypeReferenceException e) {
                    throw new RuntimeException("Unable to resolve type '" + mTypeReference.getText() + "'", e);
                }

                if (targetType instanceof RegisterType targetRegType) {
                    final int index = leftType.getRegisters().indexWhere(r -> r.getDefinition() == targetRegType.getDefinition());
                    if (index >= 0) {
                        if (resultEnumType.getValues().size() == 1 && resultEnumType.getValues().valueAt(0).equals(TypeConstants.BOOLEAN_VALUE_TRUE)) {
                            return mLeft.restrictionMap(leftType.getRegisters().valueAt(index), typeAliasResolver, resolvedExpressions, restrictionMap);
                        }
                        else if (resultEnumType.getValues().size() == 1 && resultEnumType.getValues().valueAt(0).equals(TypeConstants.BOOLEAN_VALUE_FALSE)) {
                            final ImmutableSet<RegisterType> newRegs = leftType.getRegisters().removeAt(index);
                            final Type leftTargetType = (newRegs.size() == 1)? newRegs.valueAt(0) : new RegisterUnionType(newRegs);
                            return mLeft.restrictionMap(leftTargetType, typeAliasResolver, resolvedExpressions, restrictionMap);
                        }
                        else {
                            throw new UnsupportedOperationException("Unimplemented");
                        }
                    }
                    else {
                        throw new UnsupportedOperationException("Unimplemented");
                    }
                }
                else {
                    throw new UnsupportedOperationException("Unimplemented");
                }
            }
            else {
                throw new ImpossibleSituationException("This expression always results in a Boolean expression");
            }
        }
    }

    @Override
    public sword.logic.expressions.Expression untokenize(
            ImmutableMap<Finder, ? extends TypeAliasResolver> typeAliasResolverMap,
            Map<Expression, Type> resolvedExpressions,
            MutableMap<Expression, sword.logic.expressions.Expression> outExpressionMap) {
        final sword.logic.expressions.IsExpression result = new sword.logic.expressions.IsExpression(mLeft.untokenize(typeAliasResolverMap, resolvedExpressions, outExpressionMap), mTypeReference.getText());
        outExpressionMap.put(this, result);
        return result;
    }
}
