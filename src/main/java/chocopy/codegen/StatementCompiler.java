package chocopy.codegen;

import chocopy.ast.Expr;
import chocopy.ast.Expr.Identifier;
import chocopy.ast.Stmt;
import chocopy.ast.Stmt.AssignStmt;
import chocopy.ast.Stmt.ExprStmt;
import chocopy.ast.Stmt.IfStmt;
import chocopy.ast.Stmt.ReturnStmt;
import chocopy.ast.Stmt.WhileStmt;
import chocopy.types.ValueType;

import java.util.List;

/** Emits code for statements. */
final class StatementCompiler {
    private final Assembly asm;
    private final ExpressionCompiler expressions;

    StatementCompiler(Assembly asm, ExpressionCompiler expressions) {
        this.asm = asm;
        this.expressions = expressions;
    }

    void compile(List<Stmt> statements, Frame frame) {
        for (Stmt statement : statements) {
            compile(statement, frame);
        }
    }

    private void compile(Stmt statement, Frame frame) {
        switch (statement) {
            case ExprStmt expression -> expressions.compile(expression.expr(), frame);
            case AssignStmt assign -> assign(assign, frame);
            case IfStmt branch -> branch(branch, frame);
            case WhileStmt loop -> loop(loop, frame);
            case ReturnStmt exit -> leave(exit, frame);
            default -> throw new UnsupportedOperationException(
                    statement.getClass().getSimpleName());
        }
    }

    /** The value is evaluated once, then stored in each target from left to right. */
    private void assign(AssignStmt assign, Frame frame) {
        ValueType type = expressions.typeOf(assign.value());
        expressions.compile(assign.value(), frame);
        asm.push("a0");
        for (Expr target : assign.targets()) {
            asm.emit("lw a0, 0(sp)");
            expressions.convert(type, expressions.typeOf(target));
            switch (target) {
                case Identifier name -> expressions.store(name.name(), frame);
                default -> throw new UnsupportedOperationException(
                        target.getClass().getSimpleName());
            }
        }
        asm.emit("addi sp, sp, 4");
    }

    private void leave(ReturnStmt statement, Frame frame) {
        if (statement.value() == null) {
            asm.emit("li a0, 0");
        } else {
            expressions.compileAs(statement.value(), frame.returnType(), frame);
        }
        asm.emit("j %s", frame.epilogue());
    }

    private void branch(IfStmt branch, Frame frame) {
        String otherwise = asm.newLabel();
        String end = asm.newLabel();
        expressions.compile(branch.condition(), frame);
        asm.jumpIfZero("a0", otherwise);
        compile(branch.thenBody(), frame);
        asm.emit("j %s", end);
        asm.label(otherwise);
        compile(branch.elseBody(), frame);
        asm.label(end);
    }

    private void loop(WhileStmt loop, Frame frame) {
        String start = asm.newLabel();
        String end = asm.newLabel();
        asm.label(start);
        expressions.compile(loop.condition(), frame);
        asm.jumpIfZero("a0", end);
        compile(loop.body(), frame);
        asm.emit("j %s", start);
        asm.label(end);
    }
}
