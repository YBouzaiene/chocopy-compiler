package chocopy.parser;

import chocopy.ast.Expr;
import chocopy.ast.Expr.BinaryExpr;
import chocopy.ast.Expr.BooleanLiteral;
import chocopy.ast.Expr.CallExpr;
import chocopy.ast.Expr.Identifier;
import chocopy.ast.Expr.IfExpr;
import chocopy.ast.Expr.IndexExpr;
import chocopy.ast.Expr.IntegerLiteral;
import chocopy.ast.Expr.ListExpr;
import chocopy.ast.Expr.Literal;
import chocopy.ast.Expr.MemberExpr;
import chocopy.ast.Expr.MethodCallExpr;
import chocopy.ast.Expr.NoneLiteral;
import chocopy.ast.Expr.StringLiteral;
import chocopy.ast.Expr.UnaryExpr;
import chocopy.lexer.Token;
import chocopy.lexer.TokenType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Parses expressions, one method per precedence level, loosest first:
 * conditional, or, and, not, comparison, sum, term, negation, postfix, primary.
 *
 * <p>A parenthesised expression keeps the location of its content, while an
 * enclosing node starts at the parenthesis. That is why every method records
 * its first token instead of reusing the left operand's location.
 */
final class ExpressionParser {
    private static final Set<TokenType> OR = Set.of(TokenType.OR);
    private static final Set<TokenType> AND = Set.of(TokenType.AND);
    private static final Set<TokenType> ADDITIVE = Set.of(TokenType.PLUS, TokenType.MINUS);
    private static final Set<TokenType> MULTIPLICATIVE =
            Set.of(TokenType.TIMES, TokenType.IDIV, TokenType.MOD);
    private static final Set<TokenType> COMPARISON = Set.of(
            TokenType.EQEQ, TokenType.NEQ, TokenType.LT, TokenType.GT,
            TokenType.LEQ, TokenType.GEQ, TokenType.IS);

    private final TokenStream tokens;

    ExpressionParser(TokenStream tokens) {
        this.tokens = tokens;
    }

    Expr expression() {
        Token start = tokens.peek();
        Expr value = or();
        if (!tokens.accept(TokenType.IF)) {
            return value;
        }
        Expr condition = expression();
        tokens.expect(TokenType.ELSE);
        Expr otherwise = expression();
        return new IfExpr(tokens.since(start), condition, value, otherwise);
    }

    Literal literal() {
        Token token = tokens.peek();
        Literal literal = switch (token.type()) {
            case NONE -> new NoneLiteral(token.location());
            case TRUE -> new BooleanLiteral(token.location(), true);
            case FALSE -> new BooleanLiteral(token.location(), false);
            case INTEGER -> new IntegerLiteral(token.location(), Integer.parseInt(token.text()));
            case STRING, IDSTRING -> new StringLiteral(token.location(), token.text());
            default -> throw new SyntaxError(token);
        };
        tokens.advance();
        return literal;
    }

    Identifier identifier() {
        Token name = tokens.expect(TokenType.IDENTIFIER);
        return new Identifier(name.location(), name.text());
    }

    private Expr or() {
        return leftAssociative(OR, this::and);
    }

    private Expr and() {
        return leftAssociative(AND, this::not);
    }

    private Expr not() {
        Token start = tokens.peek();
        if (tokens.accept(TokenType.NOT)) {
            Expr operand = not();
            return new UnaryExpr(tokens.since(start), "not", operand);
        }
        return comparison();
    }

    /** Comparisons do not chain: {@code a < b < c} is a syntax error. */
    private Expr comparison() {
        Token start = tokens.peek();
        Expr left = sum();
        if (COMPARISON.contains(tokens.peek().type())) {
            Token operator = tokens.advance();
            Expr right = sum();
            return new BinaryExpr(tokens.since(start), left, operator.text(), right);
        }
        return left;
    }

    private Expr sum() {
        return leftAssociative(ADDITIVE, this::term);
    }

    private Expr term() {
        return leftAssociative(MULTIPLICATIVE, this::negation);
    }

    /** One precedence level: operands joined by any of {@code operators}. */
    private Expr leftAssociative(Set<TokenType> operators, Supplier<Expr> operand) {
        Token start = tokens.peek();
        Expr left = operand.get();
        while (operators.contains(tokens.peek().type())) {
            String operator = tokens.advance().text();
            Expr right = operand.get();
            left = new BinaryExpr(tokens.since(start), left, operator, right);
        }
        return left;
    }

    private Expr negation() {
        Token start = tokens.peek();
        if (tokens.accept(TokenType.MINUS)) {
            Expr operand = negation();
            return new UnaryExpr(tokens.since(start), "-", operand);
        }
        return postfix();
    }

    /** Member access, indexing and method calls, applied left to right. */
    private Expr postfix() {
        Token start = tokens.peek();
        Expr value = primary();
        while (true) {
            if (tokens.accept(TokenType.DOT)) {
                Identifier name = identifier();
                MemberExpr member = new MemberExpr(tokens.since(start), value, name);
                if (tokens.at(TokenType.LPAREN)) {
                    List<Expr> args = arguments();
                    value = new MethodCallExpr(tokens.since(start), member, args);
                } else {
                    value = member;
                }
            } else if (tokens.accept(TokenType.LINDEX)) {
                Expr index = expression();
                tokens.expect(TokenType.RINDEX);
                value = new IndexExpr(tokens.since(start), value, index);
            } else {
                return value;
            }
        }
    }

    private Expr primary() {
        Token start = tokens.peek();
        switch (start.type()) {
            case IDENTIFIER -> {
                Identifier name = identifier();
                if (!tokens.at(TokenType.LPAREN)) {
                    return name;
                }
                List<Expr> args = arguments();
                return new CallExpr(tokens.since(start), name, args);
            }
            case LPAREN -> {
                tokens.advance();
                Expr inner = expression();
                tokens.expect(TokenType.RPAREN);
                return inner;
            }
            case LINDEX -> {
                tokens.advance();
                List<Expr> elements = expressionsUntil(TokenType.RINDEX);
                return new ListExpr(tokens.since(start), elements);
            }
            default -> {
                return literal();
            }
        }
    }

    private List<Expr> arguments() {
        tokens.expect(TokenType.LPAREN);
        return expressionsUntil(TokenType.RPAREN);
    }

    /** A possibly empty, comma separated list followed by {@code closing}. */
    private List<Expr> expressionsUntil(TokenType closing) {
        List<Expr> expressions = new ArrayList<>();
        if (!tokens.accept(closing)) {
            do {
                expressions.add(expression());
            } while (tokens.accept(TokenType.COMMA));
            tokens.expect(closing);
        }
        return expressions;
    }
}
