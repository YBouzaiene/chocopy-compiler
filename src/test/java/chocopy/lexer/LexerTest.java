package chocopy.lexer;

import static chocopy.lexer.TokenType.COLON;
import static chocopy.lexer.TokenType.DEDENT;
import static chocopy.lexer.TokenType.EOF;
import static chocopy.lexer.TokenType.EQ;
import static chocopy.lexer.TokenType.IDENTIFIER;
import static chocopy.lexer.TokenType.IDSTRING;
import static chocopy.lexer.TokenType.IF;
import static chocopy.lexer.TokenType.INDENT;
import static chocopy.lexer.TokenType.INTEGER;
import static chocopy.lexer.TokenType.LEQ;
import static chocopy.lexer.TokenType.NEWLINE;
import static chocopy.lexer.TokenType.RESERVED;
import static chocopy.lexer.TokenType.STRING;
import static chocopy.lexer.TokenType.UNRECOGNIZED;
import static org.junit.jupiter.api.Assertions.assertEquals;

import chocopy.ast.Location;

import java.util.List;

import org.junit.jupiter.api.Test;

class LexerTest {

    private static List<TokenType> types(String source) {
        return Lexer.tokenize(source).stream().map(Token::type).toList();
    }

    @Test
    void emitsIndentAndDedentAroundABlock() {
        assertEquals(
                List.of(IF, IDENTIFIER, COLON, NEWLINE, INDENT, IDENTIFIER, NEWLINE,
                        DEDENT, IDENTIFIER, NEWLINE, EOF),
                types("if a:\n    b\nc\n"));
    }

    @Test
    void ignoresBlankAndCommentLines() {
        assertEquals(List.of(IDENTIFIER, NEWLINE, IDENTIFIER, NEWLINE, EOF),
                types("# top\na  # trailing\n\n        # deeper\nb"));
    }

    @Test
    void closesAllOpenBlocksAtEndOfFile() {
        List<Token> tokens = Lexer.tokenize("if a:\n  if b:\n    c\n");
        List<Location> dedents = tokens.stream()
                .filter(token -> token.type() == DEDENT)
                .map(Token::location)
                .toList();
        assertEquals(List.of(new Location(4, 1, 4, 1), new Location(4, 2, 4, 2)), dedents);
    }

    @Test
    void reportsIndentationThatMatchesNoOuterBlock() {
        assertEquals(
                List.of(IF, IDENTIFIER, COLON, NEWLINE, INDENT, IDENTIFIER, NEWLINE,
                        UNRECOGNIZED, IDENTIFIER, NEWLINE, DEDENT, EOF),
                types("if a:\n    b\n  c\n"));
    }

    @Test
    void treatsATabAsAdvancingToAMultipleOfEight() {
        assertEquals(
                List.of(IF, IDENTIFIER, COLON, NEWLINE, INDENT, IDENTIFIER, NEWLINE,
                        IDENTIFIER, NEWLINE, DEDENT, EOF),
                types("if a:\n\tb\n        c\n"));
    }

    @Test
    void readsOperatorsByLongestMatch() {
        assertEquals(List.of(IDENTIFIER, LEQ, INTEGER, NEWLINE, EOF), types("a<=1"));
        assertEquals(List.of(IDENTIFIER, EQ, INTEGER, INTEGER, NEWLINE, EOF), types("a=01"));
    }

    @Test
    void tellsIdentifierStringsApart() {
        assertEquals(List.of(IDSTRING, STRING, NEWLINE, EOF), types("\"Node\" \"two words\""));
    }

    @Test
    void decodesEscapes() {
        assertEquals("a\t\"b\"\n\\", Lexer.tokenize("\"a\\t\\\"b\\\"\\n\\\\\"").get(0).text());
    }

    @Test
    void marksWhatItCannotRead() {
        assertEquals(List.of(UNRECOGNIZED, IDENTIFIER, NEWLINE, EOF), types("\"open"));
        assertEquals(List.of(UNRECOGNIZED, NEWLINE, EOF), types("\"bad\\q\""));
        assertEquals(List.of(UNRECOGNIZED, NEWLINE, EOF), types("2147483648"));
        assertEquals(List.of(UNRECOGNIZED, NEWLINE, EOF), types("$"));
        assertEquals(List.of(RESERVED, NEWLINE, EOF), types("import"));
    }
}
