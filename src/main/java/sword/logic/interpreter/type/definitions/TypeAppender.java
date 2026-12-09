package sword.logic.interpreter.type.definitions;

import sword.logic.interpreter.Token;

public interface TypeAppender extends TypeDefinition {
    TypeUnion appendType(Token newTypeAlias);
}
