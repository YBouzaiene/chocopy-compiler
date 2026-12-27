package chocopy.parser;

import chocopy.ast.Node.CompilerError;
import chocopy.lexer.Token;
import chocopy.lexer.TokenType;

/** Thrown at the first token that does not fit the grammar. */
final class SyntaxError extends RuntimeException {
    private final transient Token token;

    SyntaxError(Token token) {
        super(null, null, false, false);
        this.token = token;
    }

    Token token() {
        return token;
    }

    CompilerError toCompilerError() {
        // String tokens hold the decoded value; show them quoted, as in the source.
        String text = token.type() == TokenType.STRING || token.type() == TokenType.IDSTRING
                ? '"' + token.text() + '"'
                : token.text();
        String message = "Parse error near token " + token.type() + ": " + text;
        return new CompilerError(token.location(), message, true);
    }
}
