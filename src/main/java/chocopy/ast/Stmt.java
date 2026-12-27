package chocopy.ast;

import java.util.List;

/** A statement. {@code pass} has no node: it leaves nothing behind. */
public sealed interface Stmt extends Node {

    record ExprStmt(Location location, Expr expr) implements Stmt {
    }

    /** {@code a = b = value} has two targets. */
    record AssignStmt(Location location, List<Expr> targets, Expr value) implements Stmt {
    }

    /** {@code elif} appears as a single IfStmt inside {@code elseBody}. */
    record IfStmt(Location location, Expr condition, List<Stmt> thenBody, List<Stmt> elseBody)
            implements Stmt {
    }

    record WhileStmt(Location location, Expr condition, List<Stmt> body) implements Stmt {
    }

    record ForStmt(Location location, Expr.Identifier identifier, Expr iterable, List<Stmt> body)
            implements Stmt {
    }

    /** {@code value} is null for a bare {@code return}. */
    record ReturnStmt(Location location, Expr value) implements Stmt {
    }
}
