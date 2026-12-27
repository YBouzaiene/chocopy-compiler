package chocopy.codegen;

import chocopy.ast.Expr;
import chocopy.ast.Expr.Identifier;
import chocopy.ast.Expr.IndexExpr;
import chocopy.ast.Expr.MemberExpr;
import chocopy.ast.Stmt;
import chocopy.ast.Stmt.AssignStmt;
import chocopy.ast.Stmt.ExprStmt;
import chocopy.ast.Stmt.ForStmt;
import chocopy.ast.Stmt.IfStmt;
import chocopy.ast.Stmt.ReturnStmt;
import chocopy.ast.Stmt.WhileStmt;
import chocopy.types.ValueType;
import chocopy.types.ValueType.ListValueType;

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
            case ForStmt loop -> iterate(loop, frame);
            case ReturnStmt exit -> leave(exit, frame);
        }
    }

    /** The value is evaluated once, then stored in each target from left to right. */
    private void assign(AssignStmt assign, Frame frame) {
        ValueType type = expressions.typeOf(assign.value());
        expressions.compile(assign.value(), frame);
        asm.push("a0");
        for (Expr target : assign.targets()) {
            switch (target) {
                case Identifier name -> {
                    asm.emit("lw a0, 0(sp)");
                    expressions.convert(type, expressions.variableType(name.name(), frame));
                    expressions.store(name.name(), frame);
                }
                case IndexExpr element -> assignElement(element, type, frame);
                case MemberExpr member -> assignAttribute(member, type, frame);
                default -> throw new IllegalStateException("not assignable: " + target);
            }
        }
        asm.emit("addi sp, sp, 4");
    }

    /** The value is on top of the stack. */
    private void assignElement(IndexExpr element, ValueType type, Frame frame) {
        expressions.compile(element.list(), frame);
        asm.push("a0");
        expressions.compile(element.index(), frame);
        asm.push("a0");
        asm.emit("lw a0, 8(sp)");
        expressions.convert(type, expressions.typeOf(element));
        asm.pop("a1");
        asm.pop("t1");
        expressions.elementAddress("t1", "a1");
        asm.emit("sw a0, 16(t1)");
    }

    /** The value is on top of the stack. */
    private void assignAttribute(MemberExpr member, ValueType type, Frame frame) {
        expressions.compileObject(member, frame);
        asm.push("a0");
        asm.emit("lw a0, 4(sp)");
        expressions.convert(type, expressions.typeOf(member));
        asm.pop("t1");
        asm.emit("sw a0, %d(t1)", expressions.attributeOffset(member));
    }

    /**
     * The sequence and the position in it stay on the stack while the loop runs.
     * A {@code return} in the body drops them together with the whole frame.
     */
    private void iterate(ForStmt loop, Frame frame) {
        String start = asm.newLabel();
        String end = asm.newLabel();
        ValueType sequence = expressions.typeOf(loop.iterable());
        boolean string = sequence.equals(ValueType.STR);

        expressions.compile(loop.iterable(), frame);
        asm.jumpIfZero("a0", "error_none");
        asm.push("a0");
        asm.push("zero");
        asm.label(start);
        asm.emit("lw a1, 0(sp)");
        asm.emit("lw a0, 4(sp)");
        asm.emit("lw t0, 12(a0)");
        String more = asm.newLabel();
        asm.emit("blt a1, t0, %s", more);
        asm.emit("j %s", end);
        asm.label(more);
        if (string) {
            asm.emit("jal ra, str_char");
        } else {
            asm.emit("slli a1, a1, 2");
            asm.emit("add a0, a0, a1");
            asm.emit("lw a0, 16(a0)");
        }
        String variable = loop.identifier().name();
        ValueType element = string
                ? ValueType.STR : ((ListValueType) sequence).elementType();
        expressions.convert(element, expressions.variableType(variable, frame));
        expressions.store(variable, frame);
        asm.emit("lw t0, 0(sp)");
        asm.emit("addi t0, t0, 1");
        asm.emit("sw t0, 0(sp)");
        compile(loop.body(), frame);
        asm.emit("j %s", start);
        asm.label(end);
        asm.emit("addi sp, sp, 8");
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
