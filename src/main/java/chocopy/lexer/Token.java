package chocopy.lexer;

import chocopy.ast.Location;

/**
 * One token of the source program.
 *
 * @param type     kind of the token
 * @param text     source text (for string literals: the decoded value)
 * @param location first and last character covered by the token
 */
public record Token(TokenType type, String text, Location location) {
}
