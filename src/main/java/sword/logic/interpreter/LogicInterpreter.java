package sword.logic.interpreter;

import sword.logic.compiler.InvalidCircularDependencyErrorException;
import sword.collections.ImmutableHashMap;
import sword.collections.ImmutableHashSet;
import sword.collections.ImmutableList;
import sword.collections.ImmutableMap;
import sword.collections.ImmutableSet;
import sword.collections.MutableHashMap;
import sword.collections.MutableList;
import sword.collections.MutableMap;
import sword.collections.MutableSet;
import sword.logic.compiler.SemanticErrorException;
import sword.logic.compiler.SyntaxErrorException;
import sword.logic.compiler.TokenParser;
import sword.logic.compiler.UnexpectedEndOfFileException;
import sword.logic.compiler.UnresolvedReferenceException;
import sword.logic.interpreter.expressions.ArrayConstructionExpression;
import sword.logic.interpreter.expressions.ArrayValueAtExpression;
import sword.logic.interpreter.expressions.ComplexExpression;
import sword.logic.interpreter.expressions.Expression;
import sword.logic.interpreter.expressions.FunctionDefinitionExpression;
import sword.logic.interpreter.expressions.FunctionExecutionExpression;
import sword.logic.interpreter.expressions.IfExpression;
import sword.logic.interpreter.expressions.IsExpression;
import sword.logic.interpreter.expressions.LeftRightExpression;
import sword.logic.interpreter.expressions.LiteralExpression;
import sword.logic.interpreter.expressions.ReferenceExpression;
import sword.logic.interpreter.expressions.RegisterConstructionExpression;
import sword.logic.interpreter.expressions.RegisterFieldAccessExpression;
import sword.logic.interpreter.expressions.TypeReferenceExpression;
import sword.logic.interpreter.scopes.BuiltInScope;
import sword.logic.interpreter.scopes.Scope;
import sword.logic.interpreter.statements.ConstantDefinitionStatement;
import sword.logic.interpreter.statements.Statement;
import sword.logic.interpreter.statements.TypeDefinitionStatement;
import sword.logic.interpreter.type.definitions.ArrayTypeDefinition;
import sword.logic.interpreter.type.definitions.EnumTypeDefinition;
import sword.logic.interpreter.type.definitions.FunctionParameter;
import sword.logic.interpreter.type.definitions.IntTypeDefinition;
import sword.logic.interpreter.type.definitions.ReferenceTypeDefinition;
import sword.logic.interpreter.type.definitions.RegisterTypeDefinition;
import sword.logic.interpreter.type.definitions.TypeAppender;
import sword.logic.interpreter.type.definitions.TypeDefinition;
import sword.logic.interpreter.type.definitions.TypeMention;
import sword.logic.interpreter.type.definitions.TypeUnion;
import sword.logic.types.FunctionType;
import sword.logic.types.RegisterType;
import sword.logic.types.Type;
import sword.logic.types.TypeConstants;

import java.io.IOException;

import static sword.logic.compiler.PreconditionUtils.ensureNonNull;
import static sword.logic.compiler.PreconditionUtils.ensureValidState;
import static sword.logic.statements.ConstantDefinitionStatement.validConstantName;
import static sword.logic.statements.TypeDefinitionStatement.validTypeName;
import static sword.logic.types.EnumType.validEnumValueName;

public final class LogicInterpreter {

    private final TokenParser mParser;

    public LogicInterpreter(TokenParser parser) {
        ensureNonNull(parser);
        mParser = parser;
    }

    private void throwSemanticError(String message, Token token) throws SemanticErrorException {
        throw new SemanticErrorException(message, token.getLine(), token.getColumn());
    }

    private Token nextTokenOrThrow(String message) throws IOException, SyntaxErrorException, UnexpectedEndOfFileException {
        final Token token = mParser.next();
        if (token == null) {
            throw new UnexpectedEndOfFileException(message);
        }
        else {
            return token;
        }
    }

    private void validateNextToken(String expectedText, String failureMessage) throws IOException, SyntaxErrorException, SemanticErrorException, UnexpectedEndOfFileException {
        final Token token = nextTokenOrThrow(failureMessage);
        if (!token.getText().equals(expectedText)) {
            throwSemanticError(failureMessage, token);
        }
    }

    private static final class TypeMentionInterpretationResult {
        final TypeMention typeMention;
        final Token closingToken;

        TypeMentionInterpretationResult(TypeMention typeMention, Token closingToken) {
            ensureNonNull(typeMention, closingToken);
            this.typeMention = typeMention;
            this.closingToken = closingToken;
        }
    }

    private TypeMentionInterpretationResult interpretTypeMention() throws IOException, SyntaxErrorException, SemanticErrorException, UnexpectedEndOfFileException {
        final Token typeToken = nextTokenOrThrow("Expected type");
        final String typeTokenText = typeToken.getText();
        if (typeTokenText.equals(TypeConstants.INTEGER_TYPE_TEXT)) {
            validateNextToken("[", "Expected '[' after 'Int'");
            final Token minToken = nextTokenOrThrow("Expected integer literal");
            validateNextToken("..", "Expected '..'");
            final Token maxToken = nextTokenOrThrow("Expected integer literal");
            validateNextToken("]", "Expected ']'");
            final Token newToken = new Token(typeToken.getLine(), typeToken.getColumn(), TypeConstants.INTEGER_TYPE_TEXT);
            final IntTypeDefinition definition = new IntTypeDefinition(newToken, minToken, maxToken);
            // TODO: Check if the given token is not ';', like in enums of types
            return new TypeMentionInterpretationResult(definition, mParser.next());
        }
        else if (typeTokenText.equals(TypeConstants.ARRAY_TYPE_TEXT)) {
            validateNextToken("[", "Expected '[' after 'Array'");
            final TypeMentionInterpretationResult itemResult = interpretTypeMention();
            if (itemResult.closingToken.getText().equals("]")) {
                final Token newToken = new Token(typeToken.getLine(), typeToken.getColumn(), TypeConstants.ARRAY_TYPE_TEXT);
                final ArrayTypeDefinition definition = new ArrayTypeDefinition(newToken, itemResult.typeMention);
                // TODO: Check if the given token is not ';', like in enums of types
                return new TypeMentionInterpretationResult(definition, mParser.next());
            }
            else {
                throwSemanticError("Expected ']'", itemResult.closingToken);
            }
        }
        else if (validTypeName(typeTokenText)) {
            TypeAppender definition = new ReferenceTypeDefinition(typeToken);
            Token nextSeparator;
            while ((nextSeparator = nextTokenOrThrow("Expected ';' or '|'")).getText().equals("|")) {
                Token nextToken = nextTokenOrThrow("Expected register type after operator '|'");
                String nextTokenText = nextToken.getText();
                if (validTypeName(nextTokenText)) {
                    final boolean repeated;
                    if (definition instanceof ReferenceTypeDefinition refTypeDef) {
                        repeated = refTypeDef.getTypeAlias().getText().equals(nextTokenText);
                    }
                    else {
                        repeated = ((TypeUnion) definition).getTypes().anyMatch(t -> t.getText().equals(nextTokenText));
                    }

                    if (repeated) {
                        throwSemanticError("'" + nextTokenText + "is already included in this type union", nextToken);
                    }
                    else {
                        definition = definition.appendType(nextToken);
                    }
                }
                else {
                    throwSemanticError("Expected register type after operator '|'", nextToken);
                }
            }

            return new TypeMentionInterpretationResult(definition, nextSeparator);
        }
        else {
            throwSemanticError("Unknown type '" + typeTokenText + "'", typeToken);
        }

        throw new IllegalStateException("This code should be unreachable");
    }

    private static final class TypeDefinitionInterpretationResult {
        final TypeDefinition typeDefinition;
        final Token closingToken;

        TypeDefinitionInterpretationResult(TypeDefinition typeDefinition, Token closingToken) {
            ensureNonNull(typeDefinition, closingToken);
            this.typeDefinition = typeDefinition;
            this.closingToken = closingToken;
        }
    }

    private TypeDefinitionInterpretationResult interpretTypeDefinition() throws IOException, SyntaxErrorException, SemanticErrorException, UnexpectedEndOfFileException {
        final Token typeToken = nextTokenOrThrow("Expected type");
        final String typeTokenText = typeToken.getText();
        if (validEnumValueName(typeTokenText)) {
            final ImmutableList.Builder<Token> enumValues = new ImmutableList.Builder<Token>()
                    .append(typeToken);

            Token nextToken = nextTokenOrThrow("Expected '|' or ';'");
            while (nextToken.getText().equals("|")) {
                Token newEnumValue = nextTokenOrThrow("Expected enum value");
                if (validEnumValueName(newEnumValue.getText())) {
                    enumValues.append(newEnumValue);
                }
                else {
                    throwSemanticError("Invalid enum value", newEnumValue);
                }

                nextToken = nextTokenOrThrow("Expected '|' or ';'");
            }

            return new TypeDefinitionInterpretationResult(new EnumTypeDefinition(enumValues.build()), nextToken);
        }
        else if (typeTokenText.equals(TypeConstants.INTEGER_TYPE_TEXT)) {
            validateNextToken("[", "Expected '[' after 'Int'");
            final Token minToken = nextTokenOrThrow("Expected integer literal");
            validateNextToken("..", "Expected '..'");
            final Token maxToken = nextTokenOrThrow("Expected integer literal");
            validateNextToken("]", "Expected ']'");
            final Token newToken = new Token(typeToken.getLine(), typeToken.getColumn(), TypeConstants.INTEGER_TYPE_TEXT);
            final IntTypeDefinition definition = new IntTypeDefinition(newToken, minToken, maxToken);
            // TODO: Check if the given token is not ';', like in enums of types
            return new TypeDefinitionInterpretationResult(definition, mParser.next());
        }
        else if (typeTokenText.equals(TypeConstants.ARRAY_TYPE_TEXT)) {
            validateNextToken("[", "Expected '[' after 'Array'");
            final TypeMentionInterpretationResult itemResult = interpretTypeMention();
            if (itemResult.closingToken.getText().equals("]")) {
                final Token newToken = new Token(typeToken.getLine(), typeToken.getColumn(), TypeConstants.ARRAY_TYPE_TEXT);
                final ArrayTypeDefinition definition = new ArrayTypeDefinition(newToken, itemResult.typeMention);
                // TODO: Check if the given token is not ';', like in enums of types
                return new TypeDefinitionInterpretationResult(definition, mParser.next());
            }
            else {
                throwSemanticError("Expected ']'", itemResult.closingToken);
            }
        }
        else if (typeTokenText.equals("{")) {
            final ImmutableList.Builder<FunctionParameter> parametersBuilder = new ImmutableList.Builder<>();
            Token nameToken = nextTokenOrThrow("Expected property name for register");
            if (nameToken.getText().equals("}")) {
                throwSemanticError("Empty register definition", nameToken);
            }
            else {
                while (!nameToken.getText().equals("}")) {
                    if (validConstantName(nameToken.getText())) {
                        validateNextToken(":", "Expected ':' after name");
                        final TypeMentionInterpretationResult fieldTypeResult = interpretTypeMention();
                        if (fieldTypeResult.closingToken.getText().equals(";")) {
                            parametersBuilder.append(new FunctionParameter(nameToken, fieldTypeResult.typeMention));
                            nameToken = nextTokenOrThrow("Expected property name for register, or '}'");
                        }
                        else {
                            throwSemanticError("Expected ';' after type definition", fieldTypeResult.closingToken);
                        }
                    }
                    else {
                        throwSemanticError("Register field names must start with a lower-case character", nameToken);
                    }
                }

                final RegisterTypeDefinition definition = new RegisterTypeDefinition(parametersBuilder.build());
                // TODO: Check if the given token is not ';', like in enums of types
                return new TypeDefinitionInterpretationResult(definition, mParser.next());
            }
        }
        else if (validTypeName(typeTokenText)) {
            TypeAppender definition = new ReferenceTypeDefinition(typeToken);
            Token nextSeparator;
            while ((nextSeparator = nextTokenOrThrow("Expected ';' or '|'")).getText().equals("|")) {
                Token nextToken = nextTokenOrThrow("Expected register type after operator '|'");
                String nextTokenText = nextToken.getText();
                if (validTypeName(nextTokenText)) {
                    final boolean repeated;
                    if (definition instanceof ReferenceTypeDefinition refTypeDef) {
                        repeated = refTypeDef.getTypeAlias().getText().equals(nextTokenText);
                    }
                    else {
                        repeated = ((TypeUnion) definition).getTypes().anyMatch(t -> t.getText().equals(nextTokenText));
                    }

                    if (repeated) {
                        throwSemanticError("'" + nextTokenText + "is already included in this type union", nextToken);
                    }
                    else {
                        definition = definition.appendType(nextToken);
                    }
                }
                else {
                    throwSemanticError("Expected register type after operator '|'", nextToken);
                }
            }

            return new TypeDefinitionInterpretationResult(definition, nextSeparator);
        }
        else {
            throwSemanticError("Unknown type '" + typeTokenText + "'", typeToken);
        }

        throw new IllegalStateException("This code should be unreachable");
    }

    private static final class ExpressionInterpretationResult {
        final Interpretation result;
        final Token closingToken;

        ExpressionInterpretationResult(Interpretation result, Token closingToken) {
            ensureNonNull(result, closingToken);
            this.result = result;
            this.closingToken = closingToken;
        }
    }

    private ExpressionInterpretationResult interpretExpression() throws IOException, SyntaxErrorException, SemanticErrorException, UnexpectedEndOfFileException {
        final Expression[] expression = new Expression[6];

        /*
         * Operator precedence is:
         * ( ) [ ] { }               Not possible as value of this field
         * .
         * * / %
         * + -
         * == != >= <= > >
         * &
         * |
         * if then else         Not possible as value of this field
         * ->                   Not possible as value of this field
         * =                    Not possible as value of this field
         * , ;                  Not possible as value of this field
         */
        final Token[] operator = new Token[6];
        int accumulated = 0;
        Token assigningName = null;
        final MutableList<Statement> assignments = MutableList.empty();

        do {
            final Token token = nextTokenOrThrow("Expected expression");
            final String tokenText = token.getText();
            if (tokenText.equals(",") || tokenText.equals(":") || tokenText.equals(";") || tokenText.equals(")") || tokenText.equals("]") || tokenText.equals("}") || tokenText.equals(Keywords.THEN) || tokenText.equals(Keywords.ELSE)) {
                if (accumulated == 0 && !assignments.isEmpty()) {
                    return new ExpressionInterpretationResult(new StatementSetInterpretation(assignments.toImmutable()), token);
                }
                else if (accumulated % 2 == 0) {
                    throwSemanticError("Expected expression", token);
                }
                else {
                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals(".")) {
                            throw new IllegalStateException("This code should not be reached");
                        }

                        if (operatorText.equals("*") || operatorText.equals("/") || operatorText.equals("%")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals("+") || operatorText.equals("-")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals("==") || operatorText.equals("!=") || operatorText.equals(">=") || operatorText.equals("<=") || operatorText.equals(">") || operatorText.equals("<")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                        else if (operatorText.equals(Keywords.IS)) {
                            TypeReferenceExpression typeRefExp = (TypeReferenceExpression) expression[accumulated / 2];
                            expression[accumulated / 2 - 1] = new IsExpression(lastOperator, expression[accumulated / 2 - 1], typeRefExp.getReference());
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals("&")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals("|")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        throw new IllegalStateException("Something went wrong");
                    }

                    if (assigningName != null) {
                        if (tokenText.equals(";")) {
                            assignments.append(new ConstantDefinitionStatement(null, assigningName, expression[0]));
                            assigningName = null;
                            accumulated = 0;
                        }
                        else {
                            throwSemanticError("Expected ';'", token);
                        }
                    }
                    else {
                        final Expression result = assignments.isEmpty()? expression[0] :
                                new ComplexExpression(assignments.toImmutable(), expression[0]);
                        return new ExpressionInterpretationResult(result, token);
                    }
                }
            }
            else if (tokenText.equals("(")) {
                if (accumulated == 0) {
                    final ExpressionInterpretationResult result = interpretExpression();
                    if (result.result instanceof ReferenceExpression refExp && result.closingToken.getText().equals(":")) {
                        final ImmutableList.Builder<FunctionParameter> parametersBuilder = new ImmutableList.Builder<>();
                        TypeMentionInterpretationResult mentionResult = interpretTypeMention();
                        parametersBuilder.append(new FunctionParameter(refExp.getReference(), mentionResult.typeMention));
                        while (mentionResult.closingToken.getText().equals(",")) {
                            final Token paramNameToken = nextTokenOrThrow("Expected function parameter name");
                            validateNextToken(":", "Expected ':'");
                            mentionResult = interpretTypeMention();
                            parametersBuilder.append(new FunctionParameter(paramNameToken, mentionResult.typeMention));
                        }

                        if (mentionResult.closingToken.getText().equals(")")) {
                            validateNextToken("->", "Expected '->'");
                            final ImmutableList<FunctionParameter> parameters = parametersBuilder.build();
                            final ExpressionInterpretationResult funcExpressionResult = interpretExpression();
                            if (funcExpressionResult.result instanceof Expression resultExp) {
                                final Expression functionExpression = new FunctionDefinitionExpression(parameters, resultExp);
                                if (assigningName == null) {
                                    return new ExpressionInterpretationResult(functionExpression, funcExpressionResult.closingToken);
                                }
                                else if (funcExpressionResult.closingToken.getText().equals(";")) {
                                    assignments.append(new ConstantDefinitionStatement(null, assigningName, functionExpression));
                                    assigningName = null;
                                }
                                else {
                                    throwSemanticError("Expected ';'", token);
                                }
                            }
                            else {
                                throwSemanticError("Expression expected as function body", funcExpressionResult.closingToken);
                            }
                        }
                        else {
                            throwSemanticError("Expected ',' or ')'", mentionResult.closingToken);
                        }
                    }
                    else if (result.result instanceof Expression resultExp) {
                        if (result.closingToken.getText().equals(")")) {
                            expression[0] = resultExp;
                            accumulated = 1;
                        }
                        else {
                            throwSemanticError("Expected ')'", result.closingToken);
                        }
                    }
                    else {
                        throwSemanticError("Expression expected", result.closingToken);
                    }
                }
                else if (accumulated % 2 == 0) {
                    final ExpressionInterpretationResult result = interpretExpression();
                    if (result.result instanceof Expression resultExp) {
                        if (result.closingToken.getText().equals(")")) {
                            expression[accumulated / 2] = resultExp;
                            accumulated++;
                        }
                        else {
                            throwSemanticError("Expected ')'", result.closingToken);
                        }
                    }
                    else {
                        throwSemanticError("Expression expected", result.closingToken);
                    }
                }
                else if (accumulated % 2 == 1) {
                    final ImmutableList.Builder<Expression> parametersBuilder = new ImmutableList.Builder<>();
                    ExpressionInterpretationResult result;
                    while (!(result = interpretExpression()).closingToken.getText().equals(")")) {
                        if (result.result instanceof Expression resultExp) {
                            if (result.closingToken.getText().equals(",")) {
                                parametersBuilder.append(resultExp);
                            }
                            else {
                                throwSemanticError("Expected ','", result.closingToken);
                            }
                        }
                        else {
                            throwSemanticError("Expression expected as function parameter", result.closingToken);
                        }
                    }

                    if (result.result instanceof Expression resultExp) {
                        parametersBuilder.append(resultExp);
                        expression[accumulated / 2] = new FunctionExecutionExpression(token, expression[accumulated / 2], parametersBuilder.build());
                    }
                    else {
                        throwSemanticError("Expression expected as function parameter", result.closingToken);
                    }
                }
                else {
                    throwSemanticError("Unexpected '('", token);
                }
            }
            else if (tokenText.equals("[")) {
                if (accumulated % 2 == 0) {
                    throwSemanticError("Expected expression before operator", token);
                }
                else {
                    final ExpressionInterpretationResult result = interpretExpression();
                    if (result.result instanceof Expression resultExp) {
                        if (result.closingToken.getText().equals("]")) {
                            expression[accumulated / 2] = new ArrayValueAtExpression(token, result.closingToken, expression[accumulated / 2], resultExp);
                        }
                        else {
                            throwSemanticError("Expected ']'", token);
                        }
                    }
                    else {
                        throwSemanticError("Expression expected as array index", result.closingToken);
                    }
                }
            }
            else if (tokenText.equals("{")) {
                if (accumulated % 2 == 0) {
                    final ExpressionInterpretationResult result = interpretExpression();
                    if (result.result instanceof Expression resultExp) {
                        if (result.closingToken.getText().equals("}")) {
                            expression[accumulated / 2] = resultExp;
                            accumulated++;
                        }
                        else {
                            throwSemanticError("Expected '}'", result.closingToken);
                        }
                    }
                    else {
                        throwSemanticError("Expression expected", result.closingToken);
                    }
                }
                else {
                    throwSemanticError("Expected operand", token);
                }
            }
            else if (tokenText.equals(".")) {
                if (accumulated % 2 == 0) {
                    throwSemanticError("Expected reference before '.'", token);
                }
                else {
                    operator[accumulated / 2] = token;
                    accumulated++;
                }
            }
            else if (validEnumValueName(tokenText) || tokenText.charAt(0) == '"' && tokenText.charAt(tokenText.length() - 1) == '"') {
                if (accumulated % 2 == 1) {
                    throwSemanticError("Operator expected", token);
                }
                else {
                    if (accumulated > 1 && operator[accumulated / 2 - 1].getText().equals(".")) {
                        throwSemanticError("Unexpected literal expression after operator '.'", token);
                    }

                    expression[accumulated / 2] = new LiteralExpression(token);
                    accumulated++;
                }
            }
            else if (tokenText.equals(TypeConstants.ARRAY_TYPE_TEXT)) {
                validateNextToken("(", "Expected '('");
                final ImmutableList.Builder<Expression> paramsBuilder = new ImmutableList.Builder<>();
                ExpressionInterpretationResult paramExpressionResult;
                do {
                    paramExpressionResult = interpretExpression();
                    if (paramExpressionResult.result instanceof Expression resultExp) {
                        paramsBuilder.append(resultExp);
                    }
                    else {
                        throwSemanticError("Expression expected as array parameter", paramExpressionResult.closingToken);
                    }
                }
                while (paramExpressionResult.closingToken.getText().equals(","));

                if (paramExpressionResult.closingToken.getText().equals(")")) {
                    if (accumulated == 0) {
                        final Token newToken = new Token(token.getLine(), token.getColumn(), TypeConstants.ARRAY_TYPE_TEXT);
                        expression[0] = new ArrayConstructionExpression(newToken, paramsBuilder.build());
                        accumulated = 1;
                    }
                    else {
                        throw new UnsupportedOperationException("Unimplemented");
                    }
                }
                else {
                    throwSemanticError("Expected either ',' or ')'", paramExpressionResult.closingToken);
                }
            }
            else if (validTypeName(tokenText)) {
                if (accumulated == 1 && expression[0] instanceof ReferenceExpression refExp && refExp.getReference().getText().equals(Keywords.PUBLIC)) {
                    throwSemanticError("Internal types cannot be public", refExp.getReference());
                }
                else if (accumulated > 1 && accumulated % 2 == 0 && operator[accumulated / 2 - 1].getText().equals(Keywords.IS)) {
                    expression[accumulated / 2] = new TypeReferenceExpression(token);
                    accumulated++;
                }
                else {
                    Token operatorToken = mParser.next();
                    if (operatorToken.getText().equals("=")) {
                        if (assigningName != null) {
                            throwSemanticError("Unexpected operator '='. There is already an assignment pending", token);
                        }
                        else if (accumulated != 0) {
                            throwSemanticError("Unexpected operator '='. Assignments must be at the beginning of the statement", token);
                        }
                        else {
                            final TypeDefinitionInterpretationResult typeDefResult = interpretTypeDefinition();
                            if (typeDefResult.closingToken.getText().equals(";")) {
                                assignments.append(new TypeDefinitionStatement(null, token, typeDefResult.typeDefinition));
                            }
                            else {
                                throwSemanticError("Expected ';' after type definition", typeDefResult.closingToken);
                            }
                        }
                    }
                    else if (operatorToken.getText().equals("{")) {
                        final ExpressionInterpretationResult result = interpretExpression();
                        if (result.closingToken.getText().equals("}")) {
                            if (accumulated == 0) {
                                if (result.result instanceof StatementSetInterpretation statementSet) {
                                    final ImmutableList<Statement> statements = statementSet.getStatements();
                                    expression[0] = new RegisterConstructionExpression(token, statements);
                                    accumulated = 1;
                                }
                                else {
                                    throwSemanticError("Invalid register construction", result.closingToken);
                                }
                            }
                            else {
                                throw new UnsupportedOperationException("Unimplemented");
                            }
                        }
                        else {
                            throwSemanticError("Expected '}'", result.closingToken);
                        }
                    }
                    else {
                        throwSemanticError("Expected '{' or '=' after type reference", operatorToken);
                    }
                }
            }
            else if (tokenText.equals(Keywords.IF)) {
                if (accumulated == 0) {
                    final ExpressionInterpretationResult conditionResult = interpretExpression();
                    if (conditionResult.result instanceof Expression conditionExp) {
                        if (conditionResult.closingToken.getText().equals(Keywords.THEN)) {
                            final ExpressionInterpretationResult thenClauseResult = interpretExpression();
                            if (thenClauseResult.result instanceof Expression thenExp) {
                                if (thenClauseResult.closingToken.getText().equals(Keywords.ELSE)) {
                                    final ExpressionInterpretationResult elseClauseResult = interpretExpression();
                                    if (elseClauseResult.result instanceof Expression elseExp) {
                                        final Token newIfToken = new Token(token.getLine(), token.getColumn(), Keywords.IF);
                                        final Token newThenToken = new Token(conditionResult.closingToken.getLine(), conditionResult.closingToken.getColumn(), Keywords.THEN);
                                        final Token newElseToken = new Token(thenClauseResult.closingToken.getLine(), thenClauseResult.closingToken.getColumn(), Keywords.ELSE);
                                        final IfExpression ifExpression = new IfExpression(newIfToken, newThenToken, newElseToken, conditionExp, thenExp, elseExp);
                                        if (assigningName != null && elseClauseResult.closingToken.getText().equals(";")) {
                                            assignments.append(new ConstantDefinitionStatement(null, assigningName, ifExpression));
                                            assigningName = null;
                                        }
                                        else {
                                            final Expression resultExpression = assignments.isEmpty() ? ifExpression : new ComplexExpression(assignments.toImmutable(), ifExpression);
                                            return new ExpressionInterpretationResult(resultExpression, elseClauseResult.closingToken);
                                        }
                                    }
                                    else {
                                        throwSemanticError("Expression expected in else clause", elseClauseResult.closingToken);
                                    }
                                }
                                else {
                                    throwSemanticError("Expected 'else'", thenClauseResult.closingToken);
                                }
                            }
                            else {
                                throwSemanticError("Expression expected in then clause", thenClauseResult.closingToken);
                            }
                        }
                        else {
                            throwSemanticError("Expected 'then'", conditionResult.closingToken);
                        }
                    }
                    else {
                        throwSemanticError("Expression expected as if-condition", conditionResult.closingToken);
                    }
                }
                else if (accumulated % 2 == 0) {
                    throw new UnsupportedOperationException("Unimplemented");
                }
                else {
                    throwSemanticError("Expected operator", token);
                }
            }
            else if (tokenText.equals("|")) {
                if (accumulated % 2 == 0) {
                    throwSemanticError("Expected expression before operator", token);
                }
                else {
                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals(".")) {
                            throw new IllegalStateException("This code should not be reached");
                        }

                        if (operatorText.equals("*") || operatorText.equals("/") || operatorText.equals("%")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals("+") || operatorText.equals("-")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals("==") || operatorText.equals("!=") || operatorText.equals(">=") || operatorText.equals("<=") || operatorText.equals(">") || operatorText.equals("<")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals("&")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals("|")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated != 1) {
                        throw new IllegalArgumentException("This code should not be reached");
                    }

                    operator[0] = token;
                    accumulated = 2;
                }
            }
            else if (tokenText.equals("&")) {
                if (accumulated % 2 == 0) {
                    throwSemanticError("Expected expression before operator", token);
                }
                else {
                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals(".")) {
                            throw new IllegalStateException("This code should not be reached");
                        }

                        if (operatorText.equals("*") || operatorText.equals("/") || operatorText.equals("%")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals("+") || operatorText.equals("-")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals("==") || operatorText.equals("!=") || operatorText.equals(">=") || operatorText.equals("<=") || operatorText.equals(">") || operatorText.equals("<")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals("&")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    operator[accumulated / 2] = token;
                    accumulated++;
                }
            }
            else if (tokenText.equals("==") || tokenText.equals("!=") || tokenText.equals(">=") || tokenText.equals(">") || tokenText.equals("<=") || tokenText.equals("<") || tokenText.equals(Keywords.IS)) {
                if (accumulated % 2 == 0) {
                    throwSemanticError("Expected expression before operator", token);
                }
                else {
                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals(".")) {
                            throw new IllegalStateException("This code should not be reached");
                        }

                        if (operatorText.equals("*") || operatorText.equals("/") || operatorText.equals("%")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals("+") || operatorText.equals("-")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                            accumulated -= 2;
                        }
                    }

                    if (accumulated > 1) {
                        final String operatorText = operator[accumulated / 2 - 1].getText();
                        if (operatorText.equals("==") || operatorText.equals("!=") || operatorText.equals(">=") || operatorText.equals("<=") || operatorText.equals(">") || operatorText.equals("<") || operatorText.equals(Keywords.IS)) {
                            throwSemanticError("Unexpected operator '" + tokenText + "' associated with previous operator '" + operatorText + "'", token);
                        }
                    }

                    operator[accumulated / 2] = token;
                    accumulated++;
                }
            }
            else if (tokenText.equals("+") || tokenText.equals("-")) {
                if (accumulated % 2 == 0) {
                    throwSemanticError("Expected expression before operator", token);
                }
                else if (accumulated == 1) {
                    operator[0] = token;
                    accumulated = 2;
                }
                else {
                    final Token lastOperator = operator[accumulated / 2 - 1];
                    final String operatorText = lastOperator.getText();
                    if (operatorText.equals("+") || operatorText.equals("-")) {
                        expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                        operator[0] = token;
                        accumulated = 2;
                    }
                    else {
                        throw new UnsupportedOperationException("Unimplemented");
                    }
                }
            }
            else if (tokenText.equals("*") || tokenText.equals("/") || tokenText.equals("%")) {
                if (accumulated % 2 == 0) {
                    throwSemanticError("Expected expression before operator", token);
                }
                else if (accumulated == 1) {
                    operator[0] = token;
                    accumulated = 2;
                }
                else {
                    final Token lastOperator = operator[accumulated / 2 - 1];
                    final String operatorText = lastOperator.getText();
                    if (operatorText.equals(".")) {
                        throw new UnsupportedOperationException("Unimplemented");
                    }
                    else if (operatorText.equals("*") || operatorText.equals("/") || operatorText.equals("%")) {
                        expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], expression[accumulated / 2]);
                        operator[accumulated / 2 - 1] = token;
                        accumulated--;
                    }
                    else {
                        operator[accumulated / 2] = token;
                        accumulated++;
                    }
                }
            }
            else if (validConstantName(tokenText)) {
                if (accumulated == 1 && expression[0] instanceof ReferenceExpression refExp && refExp.getReference().getText().equals(Keywords.PUBLIC)) {
                    throwSemanticError("Internal constants cannot be public", refExp.getReference());
                }
                else if (accumulated % 2 == 1) {
                    throwSemanticError("Operator expected", token);
                }
                else if (accumulated > 1 && operator[accumulated / 2 - 1].getText().equals(".")) {
                    expression[accumulated / 2 - 1] = new RegisterFieldAccessExpression(operator[accumulated / 2 - 1], expression[accumulated / 2 - 1], token);
                    accumulated--;
                }
                else {
                    expression[accumulated / 2] = new ReferenceExpression(token);
                    accumulated++;
                }
            }
            else if (tokenText.charAt(0) >= '0' && tokenText.charAt(0) <= '9') {
                if (accumulated % 2 == 1) {
                    throwSemanticError("Operator expected", token);
                }
                else {
                    final LiteralExpression intExpression = new LiteralExpression(token);
                    if (accumulated == 0) {
                        expression[0] = intExpression;
                        accumulated = 1;
                    }
                    else {
                        final Token lastOperator = operator[accumulated / 2 - 1];
                        final String operatorText = lastOperator.getText();
                        if (operatorText.equals(".")) {
                            throwSemanticError("Unexpected integer literal after '.'", token);
                        }
                        else if (operatorText.equals("*") || operatorText.equals("/") || operatorText.equals("%")) {
                            expression[accumulated / 2 - 1] = new LeftRightExpression(lastOperator, expression[accumulated / 2 - 1], intExpression);
                            accumulated--;
                        }
                        else {
                            expression[accumulated / 2] = intExpression;
                            accumulated++;
                        }
                    }
                }
            }
            else if (tokenText.equals("=")) {
                if (assigningName == null && accumulated == 1 && expression[0] instanceof ReferenceExpression refExp) {
                    assigningName = refExp.getReference();
                    accumulated = 0;
                }
                else {
                    throwSemanticError("Unexpected operator '=' for assignment", token);
                }
            }
            else {
                throwSemanticError("Expected expression", token);
            }
        }
        while (true);
    }

    private ImmutableList<Statement> obtainSyntaxTree() throws IOException, SyntaxErrorException, SemanticErrorException, UnexpectedEndOfFileException {
        ImmutableSet<String> knownConstants = ImmutableHashSet.empty();
        ImmutableSet<String> knownTypes = ImmutableHashSet.empty();
        final ImmutableList.Builder<Statement> builder = new ImmutableList.Builder<>();
        Token publicKeywordToken = null;
        Token assignmentName = null;
        boolean assigningType = false; // Only relevant when assignmentName != null
        Token token;
        while ((token = mParser.next()) != null) {
            final String tokenText = token.getText();
            if (assignmentName == null) {
                if (validConstantName(tokenText)) {
                    if (!tokenText.equals(Keywords.PUBLIC) && knownConstants.contains(tokenText)) {
                        throwSemanticError("Constant \"" + tokenText + "\" already declared in this scope", token);
                    }
                    else {
                        assignmentName = token;
                        assigningType = false;
                    }
                }
                else if (validTypeName(tokenText)) {
                    if (knownTypes.contains(tokenText)) {
                        throwSemanticError("Type \"" + tokenText + "\" already declared in this scope", token);
                    }
                    else {
                        assignmentName = token;
                        assigningType = true;
                    }
                }
                else {
                    throwSemanticError("Constant names must start with a lower-case character", token);
                }
            }
            else if (tokenText.equals("=")) {
                if (assigningType) {
                    final TypeDefinitionInterpretationResult result = interpretTypeDefinition();
                    if (result.closingToken.getText().equals(";")) {
                        builder.append(new TypeDefinitionStatement(publicKeywordToken, assignmentName, result.typeDefinition));
                        knownTypes = knownTypes.add(assignmentName.getText());
                        publicKeywordToken = null;
                        assignmentName = null;
                    }
                    else {
                        throwSemanticError("Expected ';' after type definition", result.closingToken);
                    }
                }
                else {
                    final ExpressionInterpretationResult result = interpretExpression();
                    if (result.result instanceof Expression resultExp) {
                        if (result.closingToken.getText().equals(";")) {
                            builder.append(new ConstantDefinitionStatement(publicKeywordToken, assignmentName, resultExp));
                            knownConstants = knownConstants.add(assignmentName.getText());
                            publicKeywordToken = null;
                            assignmentName = null;
                        }
                        else {
                            throwSemanticError("Expected ';'", result.closingToken);
                        }
                    }
                    else {
                        throwSemanticError("Expression expected as constant definition", result.closingToken);
                    }
                }
            }
            else if (publicKeywordToken == null &&
                    (validConstantName(tokenText) || validTypeName(tokenText)) &&
                    assignmentName.getText().equals(Keywords.PUBLIC)) {
                publicKeywordToken = assignmentName;
                assignmentName = token;
                assigningType = validTypeName(tokenText);
            }
            else {
                if (assigningType) {
                    throwSemanticError("Expected '=' after type name", token);
                }
                else {
                    throwSemanticError("Expected '=' after constant name", token);
                }
            }
        }

        final ImmutableList<Statement> result = builder.build();
        if (result.anyMatch(Statement::isPublic)) {
            return result;
        }
        else {
            throw new UnexpectedEndOfFileException("No public constant or type found. This makes this code useless as nobody can access it.");
        }
    }

    private ImmutableList<Statement> removeUnusedStatements(ImmutableList<Statement> statements, Logger logger) {
        // TODO: Check types as well

        final ImmutableSet<ConstantDefinitionStatement> allConstantDefinitions = statements
                .filter(st -> st instanceof ConstantDefinitionStatement)
                .map(st -> (ConstantDefinitionStatement) st)
                .toSet();
        final MutableSet<ConstantDefinitionStatement> constantDefinitionsInUse = allConstantDefinitions.filter(Statement::isPublic).mutate();

        boolean somethingChanged = constantDefinitionsInUse.size() < allConstantDefinitions.size();
        while (somethingChanged) {
            somethingChanged = false;
            for (ConstantDefinitionStatement targetConstDef : allConstantDefinitions.filterNot(constantDefinitionsInUse::contains)) {
                final Token targetToken = targetConstDef.getName();
                final String targetText = targetToken.getText();
                if (constantDefinitionsInUse.anyMatch(constDef -> constDef.getExpression().dependencies().contains(targetText))) {
                    constantDefinitionsInUse.add(targetConstDef);
                    somethingChanged = true;
                    break;
                }
            }
        }

        for (ConstantDefinitionStatement constDef : allConstantDefinitions.filterNot(constantDefinitionsInUse::contains)) {
            logger.logActionTaken(constDef.getName(), "Private constant is unused", "Removing constant");
        }

        return statements.filter(st -> !(st instanceof ConstantDefinitionStatement constDef) || constantDefinitionsInUse.contains(constDef));
    }

    private ImmutableMap<Finder, Scope> obtainScopeMap(ImmutableList<Statement> statements) {
        final MutableMap<Finder, Scope> scopeMap = MutableHashMap.empty();

        // TODO: All these built in types uses Token that points to nothing... we should rethink this
        final BuiltInScope builtInScope = BuiltInScope.getInstance();
        final Scope rootScope = builtInScope.createWithStatements(statements);
        for (Statement statement : statements) {
            statement.findAllFinders(scopeMap, rootScope);
        }

        return scopeMap.toImmutable();
    }

    private void preventInvalidCircularDependencies(ImmutableSet<sword.logic.interpreter.statements.ConstantDefinitionStatement> allConstDefs) throws InvalidCircularDependencyErrorException {
        for (ConstantDefinitionStatement constDef : allConstDefs) {
            if (constDef.getExpression() instanceof FunctionDefinitionExpression) {
                // TODO: Implement checks for circular dependencies among functions
            }
            else {
                if (constDef.getExpression().dependencies().contains(constDef.getName().getText())) {
                    throw new InvalidCircularDependencyErrorException("Invalid circular dependency. Constant '" + constDef.getName().getText() + "' depends on itself", constDef.getName().getLine(), constDef.getName().getColumn());
                }

                // TODO: We should also check cross dependencies like a = b + 1;b = a - 1;
            }
        }
    }

    private ImmutableMap<Expression, Type> obtainTypeExpressions(ImmutableMap<Finder, Scope> scopeMap) throws UnresolvedTypeReferenceException, UnresolvedReferenceException, UnresolvedEnumValueException, SemanticErrorException {
        final ImmutableSet<Expression> allExpressions = scopeMap.keySet().filter(k -> k instanceof Expression).map(k -> (Expression) k).toSet();
        final MutableMap<Expression, Type> typedExpressions = MutableHashMap.empty();

        int lastResolved;
        do {
            lastResolved = typedExpressions.size();

            for (Expression expression : allExpressions.filterNot(typedExpressions::containsKey).toImmutable()) {
                final Type type = expression.resolveType(scopeMap.get(expression), typedExpressions);
                if (type != null) {
                    typedExpressions.put(expression, type);
                }
            }

            if (typedExpressions.size() == lastResolved) {
                throw new RuntimeException("Unable to resolve the type for " + (scopeMap.size() - typedExpressions.size()) + " out of " + typedExpressions.size());
            }
        }
        while (typedExpressions.size() < allExpressions.size());

        return typedExpressions.toImmutable();
    }

    private interface Logger {
        void logActionTaken(Token token, String reason, String actionTaken);
        void logSkippingReason(Token token, String reason);
    }

    private static final class LoggerImpl implements Logger {
        private final boolean mDisplaySkipped;

        LoggerImpl(boolean displayIgnored) {
            mDisplaySkipped = displayIgnored;
        }

        private String composeMessage(Token token, String reason) {
            return "['" + token.getText() + "' at " + token.getLine() + ":" + token.getColumn() + "] " + reason;
        }

        @Override
        public void logActionTaken(Token token, String reason, String actionTaken) {
            System.err.println(composeMessage(token, reason) + ". " + actionTaken);
        }

        @Override
        public void logSkippingReason(Token token, String reason) {
            if (mDisplaySkipped) {
                System.err.println(composeMessage(token, reason) + ". Skipped");
            }
        }
    }

    private static final class OptimizationResult {
        private final ImmutableMap<Finder, Scope> mScopeMap;
        private final ImmutableMap<Expression, Type> mTypeMap;

        OptimizationResult(ImmutableMap<Finder, Scope> scopeMap, ImmutableMap<Expression, Type> typeMap) {
            ensureNonNull(scopeMap, typeMap);
            mScopeMap = scopeMap;
            mTypeMap = typeMap;
        }

        ImmutableMap<Finder, Scope> getScopeMap() {
            return mScopeMap;
        }

        ImmutableMap<Expression, Type> getTypeMap() {
            return mTypeMap;
        }
    }

    private OptimizationResult reevaluateBodyExpressions(Expression expression, Scope scope, OptimizationResult result) {
        if (expression instanceof ArrayValueAtExpression exp) {
            final OptimizationResult halfResult = reevaluateBodyExpressions(exp.getArray(), scope, result);
            final OptimizationResult bothResult = reevaluateBodyExpressions(exp.getIndex(), scope, halfResult);
            try {
                final Type newType = exp.resolveType(scope, bothResult.getTypeMap());
                return new OptimizationResult(
                        bothResult.getScopeMap().put(expression, scope),
                        bothResult.getTypeMap().put(expression, newType));
            }
            catch (UnresolvedTypeReferenceException | UnresolvedReferenceException | SemanticErrorException e) {
                throw new RuntimeException(e);
            }
        }
        else if (expression instanceof FunctionExecutionExpression exp) {
            OptimizationResult partialResult = reevaluateBodyExpressions(exp.getFunction(), scope, result);
            for (Expression paramExp : exp.getParameters()) {
                partialResult = reevaluateBodyExpressions(paramExp, scope, partialResult);
            }

            try {
                final Type newType = exp.resolveType(scope, partialResult.getTypeMap());
                return new OptimizationResult(
                        partialResult.getScopeMap().put(expression, scope),
                        partialResult.getTypeMap().put(expression, newType));
            }
            catch (UnresolvedTypeReferenceException | UnresolvedReferenceException | SemanticErrorException e) {
                throw new RuntimeException(e);
            }
        }
        else if (expression instanceof RegisterConstructionExpression exp) {
            final Scope newScope = scope.createSubscopeWithStatements(exp.getStatements());
            for (Statement statement : exp.getStatements()) {
                if (statement instanceof ConstantDefinitionStatement constDef) {
                    result = reevaluateBodyExpressions(constDef.getExpression(), newScope, result);
                }
            }

            final RegisterType currentRegisterType = (RegisterType) result.getTypeMap().get(expression);
            final ImmutableMap.Builder<String, Type> builder = new ImmutableHashMap.Builder<>();
            for (String fieldName : currentRegisterType.getFields().keySet()) {
                for (Statement statement : exp.getStatements()) {
                    if (statement instanceof ConstantDefinitionStatement constDef && constDef.getName().getText().equals(fieldName)) {
                        builder.put(fieldName, result.getTypeMap().get(constDef.getExpression()));
                    }
                }
            }

            return new OptimizationResult(
                    result.getScopeMap().put(expression, scope),
                    result.getTypeMap().put(expression, new RegisterType(currentRegisterType.getDefinition(), builder.build())));
        }
        else if (expression instanceof LeftRightExpression exp) {
            final OptimizationResult leftAppliedResult = reevaluateBodyExpressions(exp.getLeft(), scope, result);
            final OptimizationResult bothSidesAppliedResult = reevaluateBodyExpressions(exp.getRight(), scope, leftAppliedResult);
            try {
                final Type newType = exp.resolveType(scope, bothSidesAppliedResult.getTypeMap());
                return new OptimizationResult(
                        bothSidesAppliedResult.getScopeMap().put(expression, scope),
                        bothSidesAppliedResult.getTypeMap().put(expression, newType));
            }
            catch (UnresolvedTypeReferenceException | UnresolvedReferenceException | SemanticErrorException e) {
                throw new RuntimeException(e);
            }
        }
        else if (expression instanceof LiteralExpression) {
            return new OptimizationResult(
                    result.getScopeMap().put(expression, scope),
                    result.getTypeMap());
        }
        else if (expression instanceof ReferenceExpression exp) {
            try {
                return new OptimizationResult(
                        result.getScopeMap().put(expression, scope),
                        result.getTypeMap().put(expression, scope.resolveType(exp.getReference(), result.getTypeMap())));
            }
            catch (Throwable t) {
                throw new RuntimeException("Type should be already resolved", t);
            }
        }
        else {
            throw new UnsupportedOperationException("Unimplemented for " + expression.getClass().getSimpleName());
        }
    }

    private OptimizationResult optimizeTypeExpressions(
            ImmutableMap<Finder, Scope> scopeMap,
            ImmutableMap<Expression, Type> typeMap,
            Logger logger) {
        OptimizationResult result = new OptimizationResult(scopeMap, typeMap);
        int iteration = 0;
        boolean somethingChanged;
        do {
            if (++iteration >= 50) {
                throw new RuntimeException("Infinite loop?");
            }

            somethingChanged = false;
            final ImmutableMap<Expression, Type> currentTypeMap = result.getTypeMap();
            final ImmutableMap<Finder, Scope> currentScopeMap = result.getScopeMap();

            final ImmutableSet<ConstantDefinitionStatement> allFunctions = currentScopeMap.keySet()
                    .filter(f -> f instanceof ConstantDefinitionStatement constDef && constDef.getExpression() instanceof FunctionDefinitionExpression)
                    .map(f -> (ConstantDefinitionStatement) f)
                    .toSet();

            for (ConstantDefinitionStatement funcDefStatement : allFunctions) {
                final Scope funcDefScope = currentScopeMap.get(funcDefStatement);
                final Token funcNameToken = funcDefStatement.getName();
                final String funcName = funcNameToken.getText();
                final FunctionDefinitionExpression funcDefExp = (FunctionDefinitionExpression) funcDefStatement.getExpression();
                if (funcDefStatement.isPublic()) {
                    logger.logSkippingReason(funcNameToken, "Function is public, so params should not be optimized");
                }
                else {
                    final ImmutableSet<FunctionExecutionExpression> allFunctionCalls = currentScopeMap.keySet()
                            .filter(f ->
                                    f instanceof FunctionExecutionExpression funcExec &&
                                    funcExec.getFunction() instanceof ReferenceExpression funcRef &&
                                    funcRef.getReference().getText().equals(funcName) &&
                                    (funcDefScope == currentScopeMap.get(f) || funcDefScope.contains(currentScopeMap.get(f))))
                            .map(f -> (FunctionExecutionExpression) f)
                            .toSet();
                    final ImmutableSet<ReferenceExpression> allFunctionCallRefs = allFunctionCalls
                            .map(exp -> (ReferenceExpression) exp.getFunction())
                            .toSet();
                    final ImmutableSet<ReferenceExpression> allFuncRefs = currentScopeMap.keySet()
                            .filter(f ->
                                    f instanceof ReferenceExpression refExp &&
                                    refExp.getReference().getText().equals(funcName) &&
                                    (funcDefScope == currentScopeMap.get(f) || funcDefScope.contains(currentScopeMap.get(f))))
                            .map(f -> (ReferenceExpression) f)
                            .toSet();

                    if (allFuncRefs.isEmpty()) {
                        throw new RuntimeException("Unused function should have been removed in a previous optimization stage");
                    }
                    else if (allFuncRefs.equalSet(allFunctionCallRefs)) {
                        final FunctionType funcType = (FunctionType) currentTypeMap.get(funcDefExp);
                        final ImmutableList<Type> definedParamTypes = funcType.getParameterTypes();
                        final ImmutableList<Type> delimitedParamTypes = definedParamTypes.indexes().map(paramIndex -> allFunctionCalls
                                .map(call -> currentTypeMap.get(call.getParameters().valueAt(paramIndex)))
                                .reduce(Type::getUnion));
                        if (definedParamTypes.indexes().allMatch(i -> definedParamTypes.valueAt(i).equals(delimitedParamTypes.valueAt(i)))) {
                            logger.logSkippingReason(funcNameToken, "Function params are already optimal");
                        }
                        else {
                            logger.logActionTaken(funcNameToken, "function params can be delimited to (" + delimitedParamTypes.map(Object::toString).reduce((a, b) -> a + ", " + b) + ")", "Adjusting params");
                            final ImmutableMap.Builder<Token, Type> newParamsBuilder = new ImmutableHashMap.Builder<>();
                            for (int paramIndex : funcDefExp.getParameters().indexes()) {
                                newParamsBuilder.put(funcDefExp.getParameters().valueAt(paramIndex).getName(), delimitedParamTypes.valueAt(paramIndex));
                            }

                            final Scope newScope = funcDefScope.createSubscopeWithResolvedParameters(newParamsBuilder.build());
                            final OptimizationResult bodyOptimizationResult = reevaluateBodyExpressions(funcDefExp.getBody(), newScope, result);
                            result = new OptimizationResult(bodyOptimizationResult.getScopeMap(), bodyOptimizationResult.getTypeMap().put(funcDefExp,
                                    new FunctionType(delimitedParamTypes, bodyOptimizationResult.getTypeMap().get(funcDefExp.getBody()))));
                            somethingChanged = true;
                            break;
                        }
                    }
                    else {
                        logger.logSkippingReason(funcNameToken, "There are references to this method that are not used directly as a function call");
                    }
                }
            }
        }
        while (somethingChanged);

        return result;
    }

    public Result interpret() throws IOException, SyntaxErrorException, SemanticErrorException, InvalidCircularDependencyErrorException, UnexpectedEndOfFileException, UnresolvedTypeReferenceException, UnresolvedEnumValueException, UnresolvedReferenceException {
        final ImmutableList<Statement> allStatements = obtainSyntaxTree();
        final Logger logger = new LoggerImpl(true);
        final ImmutableList<Statement> statements = removeUnusedStatements(allStatements, logger);
        final ImmutableMap<Finder, Scope> initialScopeMap = obtainScopeMap(statements);
        preventInvalidCircularDependencies(initialScopeMap.keySet()
                .filter(f -> f instanceof ConstantDefinitionStatement)
                .map(f -> (ConstantDefinitionStatement) f)
                .toSet());
        final ImmutableMap<Expression, Type> obtainedTypeExpressions = obtainTypeExpressions(initialScopeMap);
        final OptimizationResult optimizationResult = optimizeTypeExpressions(initialScopeMap, obtainedTypeExpressions, logger);
        final ImmutableMap<Finder, Scope> scopeMap = optimizationResult.getScopeMap();
        final ImmutableMap<Expression, Type> resolvedExpressions = optimizationResult.getTypeMap();
        final MutableMap<Expression, sword.logic.expressions.Expression> expressionMap = MutableHashMap.empty();
        final ImmutableList<sword.logic.statements.Statement> resultStatements = statements.map(st -> st.untokenize(scopeMap, resolvedExpressions, expressionMap));
        final ImmutableSet<Expression> allExpressions = resolvedExpressions.keySet();
        ensureValidState(allExpressions.equalSet(expressionMap.keySet()));

        final ImmutableMap.Builder<sword.logic.expressions.Expression, Type> resultTypeMapBuilder = new ImmutableHashMap.Builder<>();
        for (Expression exp : allExpressions) {
            resultTypeMapBuilder.put(expressionMap.get(exp), resolvedExpressions.get(exp));
        }

        return new Result(resultStatements, resultTypeMapBuilder.build());
    }

    public static final class Result {
        private final ImmutableList<sword.logic.statements.Statement> mStatements;
        private final ImmutableMap<sword.logic.expressions.Expression, Type> mExpressionTypeMap;

        Result(ImmutableList<sword.logic.statements.Statement> statements, ImmutableMap<sword.logic.expressions.Expression, Type> expressionTypeMap) {
            ensureNonNull(statements, expressionTypeMap);
            mStatements = statements;
            mExpressionTypeMap = expressionTypeMap;
        }

        public ImmutableList<sword.logic.statements.Statement> getStatements() {
            return mStatements;
        }

        public ImmutableMap<sword.logic.expressions.Expression, Type> getExpressionTypeMap() {
            return mExpressionTypeMap;
        }
    }
}
