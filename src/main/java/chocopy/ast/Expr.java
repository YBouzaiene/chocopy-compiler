package chocopy.ast;

import java.util.List;

/** An expression. */
public sealed interface Expr extends Node {

    /** A constant written directly in the source. */
    sealed interface Literal extends Expr {
    }

    record NoneLiteral(Location location) implements Literal {
    }

    record BooleanLiteral(Location location, boolean value) implements Literal {
    }

    record IntegerLiteral(Location location, int value) implements Literal {
    }

    record StringLiteral(Location location, String value) implements Literal {
    }

    record Identifier(Location location, String name) implements Expr {
    }

    record UnaryExpr(Location location, String operator, Expr operand) implements Expr {
    }

    record BinaryExpr(Location location, Expr left, String operator, Expr right) implements Expr {
    }

    /** {@code thenExpr if condition else elseExpr} */
    record IfExpr(Location location, Expr condition, Expr thenExpr, Expr elseExpr)
            implements Expr {
    }

    record ListExpr(Location location, List<Expr> elements) implements Expr {
    }

    record IndexExpr(Location location, Expr list, Expr index) implements Expr {
    }

    record MemberExpr(Location location, Expr object, Identifier member) implements Expr {
    }

    record CallExpr(Location location, Identifier function, List<Expr> args) implements Expr {
    }

    record MethodCallExpr(Location location, MemberExpr method, List<Expr> args) implements Expr {
    }
}
