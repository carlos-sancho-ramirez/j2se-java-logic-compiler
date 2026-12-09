package sword.logic.interpreter.type.definitions;

import sword.collections.ImmutableList;
import sword.collections.ImmutableListExtensions;
import sword.logic.interpreter.Token;
import sword.logic.interpreter.UnresolvedTypeReferenceException;
import sword.logic.types.RegisterType;
import sword.logic.types.RegisterUnionType;
import sword.logic.types.Type;

import static sword.logic.compiler.PreconditionUtils.ensureValidArguments;
import static sword.logic.statements.TypeDefinitionStatement.validTypeName;

public final class TypeUnion implements TypeMention, TypeAppender {
    private final ImmutableList<Token> mTypes;

    public TypeUnion(ImmutableList<Token> typeList) {
        ensureValidArguments(!typeList.isEmpty() &&
                typeList.allMatch(t -> validTypeName(t.getText())) &&
                typeList.toSet().size() == typeList.size());
        mTypes = typeList;
    }

    public ImmutableList<Token> getTypes() {
        return mTypes;
    }

    @Override
    public TypeUnion appendType(Token newTypeAlias) {
        return new TypeUnion(mTypes.append(newTypeAlias));
    }

    @Override
    public Type resolve(TypeAliasResolver resolver) throws UnresolvedTypeReferenceException {
        return new RegisterUnionType(ImmutableListExtensions.mapThrowing(mTypes, token -> {
            final Type resolved = resolver.resolveTypeAlias(token);
            if (resolved instanceof RegisterType regType) {
                return regType;
            }
            else {
                throw new UnresolvedTypeReferenceException(token);
            }
        }).toSet());
    }

    @Override
    public Type untokenize() {
        return null;
    }
}
