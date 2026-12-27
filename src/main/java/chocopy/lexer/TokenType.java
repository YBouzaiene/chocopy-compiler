package chocopy.lexer;

/** Kinds of tokens. The names appear in syntax error messages. */
public enum TokenType {
    // Literals and names
    IDENTIFIER,
    INTEGER,
    /** A string literal whose content is not a valid identifier. */
    STRING,
    /** A string literal that looks like an identifier, so it may name a type. */
    IDSTRING,

    // Layout
    NEWLINE,
    INDENT,
    DEDENT,
    EOF,

    // Keywords
    FALSE("False"),
    NONE("None"),
    TRUE("True"),
    AND("and"),
    CLASS("class"),
    DEF("def"),
    ELIF("elif"),
    ELSE("else"),
    FOR("for"),
    GLOBAL("global"),
    IF("if"),
    IN("in"),
    IS("is"),
    NONLOCAL("nonlocal"),
    NOT("not"),
    OR("or"),
    PASS("pass"),
    RETURN("return"),
    WHILE("while"),

    // Operators and punctuation
    PLUS("+"),
    MINUS("-"),
    TIMES("*"),
    IDIV("//"),
    MOD("%"),
    LT("<"),
    GT(">"),
    LEQ("<="),
    GEQ(">="),
    EQEQ("=="),
    NEQ("!="),
    EQ("="),
    LPAREN("("),
    RPAREN(")"),
    LINDEX("["),
    RINDEX("]"),
    COMMA(","),
    COLON(":"),
    DOT("."),
    ARROW("->"),

    // Invalid input
    /** A Python keyword that ChocoPy reserves but does not use. */
    RESERVED,
    /** Anything the lexer cannot make sense of; the parser rejects it. */
    UNRECOGNIZED;

    private final String spelling;

    TokenType() {
        this(null);
    }

    TokenType(String spelling) {
        this.spelling = spelling;
    }

    /** The fixed source text of this token, or null if it varies. */
    public String spelling() {
        return spelling;
    }
}
