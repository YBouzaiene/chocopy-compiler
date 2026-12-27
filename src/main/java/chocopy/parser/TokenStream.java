package chocopy.parser;

import chocopy.ast.Location;
import chocopy.lexer.Token;
import chocopy.lexer.TokenType;

import java.util.List;

/** A cursor over the token list with the few operations a parser needs. */
final class TokenStream {
    private final List<Token> tokens;
    private int position;

    TokenStream(List<Token> tokens) {
        this.tokens = tokens;
    }

    Token peek() {
        return tokens.get(position);
    }

    /** True if the token {@code offset} places ahead has the given type. */
    boolean peekIs(int offset, TokenType type) {
        int index = Math.min(position + offset, tokens.size() - 1);
        return tokens.get(index).type() == type;
    }

    boolean at(TokenType type) {
        return peek().type() == type;
    }

    /** Consumes and returns the current token; EOF is never consumed. */
    Token advance() {
        Token token = peek();
        if (token.type() != TokenType.EOF) {
            position++;
        }
        return token;
    }

    /** Consumes the current token if it has the given type. */
    boolean accept(TokenType type) {
        if (!at(type)) {
            return false;
        }
        advance();
        return true;
    }

    Token expect(TokenType type) {
        if (!at(type)) {
            throw new SyntaxError(peek());
        }
        return advance();
    }

    Location previousLocation() {
        return tokens.get(position - 1).location();
    }

    /** The range from {@code start} to the last consumed token. */
    Location since(Token start) {
        return Location.spanning(start.location(), previousLocation());
    }
}
