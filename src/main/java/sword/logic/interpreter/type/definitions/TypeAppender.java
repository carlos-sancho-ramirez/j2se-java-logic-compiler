package sword.logic.interpreter.type.definitions;

import sword.logic.interpreter.Token;

public interface TypeAppender extends TypeMention {
    TypeUnion appendType(Token newTypeAlias);
}
