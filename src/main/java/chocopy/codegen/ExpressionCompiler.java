package chocopy.codegen;

import chocopy.ast.Expr;
import chocopy.ast.Expr.BinaryExpr;
import chocopy.ast.Expr.BooleanLiteral;
import chocopy.ast.Expr.CallExpr;
import chocopy.ast.Expr.Identifier;
import chocopy.ast.Expr.IfExpr;
import chocopy.ast.Expr.IntegerLiteral;
import chocopy.ast.Expr.NoneLiteral;
import chocopy.ast.Expr.StringLiteral;
import chocopy.ast.Expr.UnaryExpr;
import chocopy.semantic.Annotations;
import chocopy.types.ValueType;

/** Emits code that leaves the value of an expression in {@code a0}. */
final class ExpressionCompiler {
    private final Assembly asm;
    private final DataSection data;
    private final Annotations annotations;

    ExpressionCompiler(Assembly asm, DataSection data, Annotations annotations) {
        this.asm = asm;
        this.data = data;
        this.annotations = annotations;
    }

    ValueType typeOf(Expr expression) {
        return (ValueType) annotations.typeOf(expression);
    }

    /** Evaluates an expression whose value is going to be used as a {@code target}. */
    void compileAs(Expr expression, ValueType target, Frame frame) {
        compile(expression, frame);
        convert(typeOf(expression), target);
    }

    /**
     * {@code int} and {@code bool} are plain words. Wherever an object is
     * expected instead, the word has to be wrapped into one.
     */
    void convert(ValueType from, ValueType to) {
        if (to.equals(ValueType.INT) || to.equals(ValueType.BOOL)) {
            return;
        }
        if (from.equals(ValueType.INT)) {
            asm.emit("jal ra, box_int");
        } else if (from.equals(ValueType.BOOL)) {
            asm.emit("jal ra, box_bool");
        }
    }

    void compile(Expr expression, Frame frame) {
        switch (expression) {
            case NoneLiteral ignored -> asm.emit("li a0, 0");
            case IntegerLiteral number -> asm.emit("li a0, %d", number.value());
            case BooleanLiteral bool -> asm.emit("li a0, %d", bool.value() ? 1 : 0);
            case StringLiteral string -> asm.emit("la a0, %s", data.string(string.value()));
            case Identifier name -> load(name.name(), frame);
            case UnaryExpr unary -> unary(unary, frame);
            case BinaryExpr binary -> binary(binary, frame);
            case IfExpr choice -> choice(choice, frame);
            case CallExpr call -> call(call, frame);
            default -> throw new UnsupportedOperationException(
                    expression.getClass().getSimpleName());
        }
    }

    void load(String name, Frame frame) {
        switch (frame.scope().lookup(name)) {
            case Binding.Global global -> asm.emit("lw a0, %s", global.label());
            case Binding.Local local -> asm.emit("lw a0, %d(%s)",
                    local.offset(), framePointer(local.depth(), frame));
            case Binding.Function ignored -> throw new IllegalStateException(name);
        }
    }

    /** Stores {@code a0} into a variable. */
    void store(String name, Frame frame) {
        switch (frame.scope().lookup(name)) {
            case Binding.Global global -> asm.emit("sw a0, %s, t0", global.label());
            case Binding.Local local -> asm.emit("sw a0, %d(%s)",
                    local.offset(), framePointer(local.depth(), frame));
            case Binding.Function ignored -> throw new IllegalStateException(name);
        }
    }

    /**
     * The register holding the frame pointer of the enclosing function at
     * {@code depth}: {@code fp} itself, or {@code t0} after following static links.
     */
    private String framePointer(int depth, Frame frame) {
        if (depth == frame.depth()) {
            return "fp";
        }
        asm.emit("lw t0, %d(fp)", frame.staticLinkOffset(frame.depth()));
        for (int level = frame.depth() - 1; level > depth; level--) {
            asm.emit("lw t0, %d(t0)", frame.staticLinkOffset(level));
        }
        return "t0";
    }

    private void unary(UnaryExpr unary, Frame frame) {
        compile(unary.operand(), frame);
        asm.emit(unary.operator().equals("-") ? "neg a0, a0" : "seqz a0, a0");
    }

    private void binary(BinaryExpr binary, Frame frame) {
        String operator = binary.operator();
        if (operator.equals("and") || operator.equals("or")) {
            // The left value is the result if it already decides it.
            String end = asm.newLabel();
            compile(binary.left(), frame);
            if (operator.equals("and")) {
                asm.jumpIfZero("a0", end);
            } else {
                asm.jumpIfNotZero("a0", end);
            }
            compile(binary.right(), frame);
            asm.label(end);
            return;
        }
        compile(binary.left(), frame);
        asm.push("a0");
        compile(binary.right(), frame);
        asm.pop("t1");
        // Now t1 is the left operand and a0 the right one.
        switch (operator) {
            case "+" -> asm.emit("add a0, t1, a0");
            case "-" -> asm.emit("sub a0, t1, a0");
            case "*" -> asm.emit("mul a0, t1, a0");
            case "//" -> floorDivide();
            case "%" -> floorRemainder();
            case "<" -> asm.emit("slt a0, t1, a0");
            case ">" -> asm.emit("slt a0, a0, t1");
            case "<=" -> {
                asm.emit("slt a0, a0, t1");
                asm.emit("seqz a0, a0");
            }
            case ">=" -> {
                asm.emit("slt a0, t1, a0");
                asm.emit("seqz a0, a0");
            }
            case "==", "is" -> {
                asm.emit("xor a0, t1, a0");
                asm.emit("seqz a0, a0");
            }
            case "!=" -> {
                asm.emit("xor a0, t1, a0");
                asm.emit("snez a0, a0");
            }
            default -> throw new UnsupportedOperationException(operator);
        }
    }

    // RISC-V rounds towards zero, Python towards minus infinity. The two differ
    // when there is a remainder and the operands have opposite signs.

    private void floorDivide() {
        String done = asm.newLabel();
        asm.emit("div t2, t1, a0");
        asm.emit("rem t3, t1, a0");
        asm.emit("beqz t3, %s", done);
        asm.emit("xor t3, t3, a0");
        asm.emit("bgez t3, %s", done);
        asm.emit("addi t2, t2, -1");
        asm.label(done);
        asm.emit("mv a0, t2");
    }

    private void floorRemainder() {
        String done = asm.newLabel();
        asm.emit("rem t2, t1, a0");
        asm.emit("beqz t2, %s", done);
        asm.emit("xor t3, t2, a0");
        asm.emit("bgez t3, %s", done);
        asm.emit("add t2, t2, a0");
        asm.label(done);
        asm.emit("mv a0, t2");
    }

    private void choice(IfExpr choice, Frame frame) {
        String otherwise = asm.newLabel();
        String end = asm.newLabel();
        compile(choice.condition(), frame);
        asm.jumpIfZero("a0", otherwise);
        compileAs(choice.thenExpr(), typeOf(choice), frame);
        asm.emit("j %s", end);
        asm.label(otherwise);
        compileAs(choice.elseExpr(), typeOf(choice), frame);
        asm.label(end);
    }

    /** Arguments are pushed left to right and popped again by the caller. */
    private void call(CallExpr call, Frame frame) {
        Binding.Function function =
                (Binding.Function) frame.scope().lookup(call.function().name());
        int pushed = call.args().size();
        if (function.depth() > 1) {
            // Static link: the frame of the function the callee is declared in.
            asm.push(framePointer(function.depth() - 1, frame));
            pushed++;
        }
        for (int i = 0; i < call.args().size(); i++) {
            compileAs(call.args().get(i), function.type().parameters().get(i), frame);
            asm.push("a0");
        }
        asm.emit("jal ra, %s", function.label());
        if (pushed > 0) {
            asm.emit("addi sp, sp, %d", 4 * pushed);
        }
    }
}
