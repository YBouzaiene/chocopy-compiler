package chocopy.lexer;

import chocopy.ast.Location;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Splits a ChocoPy program into tokens, one physical line at a time.
 *
 * <p>Blocks are delimited by indentation: a stack of indentation widths decides
 * when to emit INDENT and DEDENT. Blank lines and comment-only lines are
 * ignored. The lexer never fails; bad input becomes an UNRECOGNIZED token,
 * which the parser then reports.
 */
public final class Lexer {
    private static final int TAB_WIDTH = 8;
    private static final Pattern LINE_BREAK = Pattern.compile("\r\n|\r|\n");
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    private static final Set<String> RESERVED_WORDS = Set.of(
            "as", "assert", "async", "await", "break", "continue", "del", "except",
            "finally", "from", "import", "lambda", "raise", "try", "with", "yield");

    private static final Map<String, TokenType> KEYWORDS = new HashMap<>();
    private static final Map<String, TokenType> SYMBOLS = new HashMap<>();

    static {
        for (TokenType type : TokenType.values()) {
            String spelling = type.spelling();
            if (spelling != null) {
                boolean word = Character.isLetter(spelling.charAt(0));
                (word ? KEYWORDS : SYMBOLS).put(spelling, type);
            }
        }
    }

    private final List<Token> tokens = new ArrayList<>();
    private final Deque<Integer> indents = new ArrayDeque<>();

    private String line;
    private int lineNumber;
    private int position;

    private Lexer() {
        indents.push(0);
    }

    /** Returns the tokens of {@code source}; the last one is always EOF. */
    public static List<Token> tokenize(String source) {
        Lexer lexer = new Lexer();
        String[] lines = LINE_BREAK.split(source, -1);
        // A final line break does not start another line.
        int count = lines[lines.length - 1].isEmpty() ? lines.length - 1 : lines.length;
        for (int i = 0; i < count; i++) {
            lexer.scanLine(lines[i], i + 1);
        }
        lexer.finish(count + 1);
        return lexer.tokens;
    }

    private void scanLine(String text, int number) {
        line = text;
        lineNumber = number;
        position = 0;

        int width = 0;
        while (position < line.length() && isBlank(line.charAt(position))) {
            width = line.charAt(position) == '\t' ? (width / TAB_WIDTH + 1) * TAB_WIDTH : width + 1;
            position++;
        }
        if (position == line.length() || line.charAt(position) == '#') {
            return;
        }

        indentTo(width);
        while (position < line.length() && line.charAt(position) != '#') {
            if (isBlank(line.charAt(position))) {
                position++;
            } else {
                scanToken();
            }
        }
        // NEWLINE sits just past the last character, even if a comment precedes it.
        add(TokenType.NEWLINE, "", line.length() + 1, line.length() + 1);
    }

    private void indentTo(int width) {
        int characters = position;
        if (width > indents.peek()) {
            indents.push(width);
            add(TokenType.INDENT, line.substring(0, characters), 1, characters);
            return;
        }
        if (width < indents.peek() && !indents.contains(width)) {
            // The line will be rejected, so leave the open blocks as they are.
            add(TokenType.UNRECOGNIZED, "<bad indentation>", 1, characters);
            return;
        }
        while (width < indents.peek()) {
            indents.pop();
            add(TokenType.DEDENT, "", 1, characters);
        }
    }

    private void finish(int endLine) {
        lineNumber = endLine;
        // Blocks closed by the end of file get columns 1, 2, ... from the inside out,
        // which keeps the end positions of nested nodes distinct.
        for (int column = 1; indents.peek() > 0; column++) {
            indents.pop();
            add(TokenType.DEDENT, "", column, column);
        }
        add(TokenType.EOF, "", 1, 1);
    }

    private void scanToken() {
        char c = line.charAt(position);
        if (isDigit(c)) {
            scanNumber();
        } else if (isLetter(c)) {
            scanWord();
        } else if (c == '"') {
            scanString();
        } else {
            scanSymbol();
        }
    }

    private void scanNumber() {
        int start = position;
        // A leading zero stands alone, so "007" is three literals.
        if (line.charAt(position++) != '0') {
            while (position < line.length() && isDigit(line.charAt(position))) {
                position++;
            }
        }
        String digits = line.substring(start, position);
        boolean fits = digits.length() <= 10 && Long.parseLong(digits) <= Integer.MAX_VALUE;
        add(fits ? TokenType.INTEGER : TokenType.UNRECOGNIZED, digits, start + 1, position);
    }

    private void scanWord() {
        int start = position;
        while (position < line.length()
                && (isLetter(line.charAt(position)) || isDigit(line.charAt(position)))) {
            position++;
        }
        String word = line.substring(start, position);
        TokenType type = RESERVED_WORDS.contains(word)
                ? TokenType.RESERVED
                : KEYWORDS.getOrDefault(word, TokenType.IDENTIFIER);
        add(type, word, start + 1, position);
    }

    private void scanString() {
        int start = position;
        StringBuilder value = new StringBuilder();
        boolean badContent = false;
        int i = start + 1;
        while (i < line.length() && line.charAt(i) != '"') {
            char c = line.charAt(i++);
            if (c == '\\' && i < line.length()) {
                switch (line.charAt(i++)) {
                    case 'n' -> value.append('\n');
                    case 't' -> value.append('\t');
                    case '"' -> value.append('"');
                    case '\\' -> value.append('\\');
                    default -> badContent = true;
                }
            } else if (c >= 32 && c <= 126) {
                value.append(c);
            } else {
                badContent = true;
            }
        }

        if (i >= line.length()) {
            // Unterminated: report the quote and carry on with what follows it.
            position = start + 1;
            add(TokenType.UNRECOGNIZED, "\"", start + 1, start + 1);
            return;
        }

        position = i + 1;
        if (badContent) {
            String raw = line.substring(start, position);
            add(TokenType.UNRECOGNIZED, raw + " <bad escape>", start + 1, position);
        } else {
            TokenType type = IDENTIFIER.matcher(value).matches() ? TokenType.IDSTRING : TokenType.STRING;
            add(type, value.toString(), start + 1, position);
        }
    }

    private void scanSymbol() {
        int start = position;
        // Longest match first: "<=" before "<".
        for (int length = 2; length >= 1; length--) {
            if (start + length <= line.length()) {
                String candidate = line.substring(start, start + length);
                TokenType type = SYMBOLS.get(candidate);
                if (type != null) {
                    position += length;
                    add(type, candidate, start + 1, position);
                    return;
                }
            }
        }
        position++;
        add(TokenType.UNRECOGNIZED, line.substring(start, position), start + 1, position);
    }

    private void add(TokenType type, String text, int firstColumn, int lastColumn) {
        tokens.add(new Token(type, text,
                new Location(lineNumber, firstColumn, lineNumber, lastColumn)));
    }

    private static boolean isBlank(char c) {
        return c == ' ' || c == '\t' || c == '\f';
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isLetter(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_';
    }
}
