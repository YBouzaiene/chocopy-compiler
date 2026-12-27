package chocopy.codegen;

import chocopy.ast.Expr;
import chocopy.ast.Expr.BinaryExpr;
import chocopy.ast.Expr.BooleanLiteral;
import chocopy.ast.Expr.CallExpr;
import chocopy.ast.Expr.Identifier;
import chocopy.ast.Expr.IfExpr;
import chocopy.ast.Expr.IndexExpr;
import chocopy.ast.Expr.IntegerLiteral;
import chocopy.ast.Expr.ListExpr;
import chocopy.ast.Expr.MemberExpr;
import chocopy.ast.Expr.MethodCallExpr;
import chocopy.ast.Expr.NoneLiteral;
import chocopy.ast.Expr.StringLiteral;
import chocopy.ast.Expr.UnaryExpr;
import chocopy.semantic.Annotations;
import chocopy.types.ValueType;
import chocopy.types.ValueType.ClassValueType;
import chocopy.types.ValueType.ListValueType;

import java.util.Map;

/** Emits code that leaves the value of an expression in {@code a0}. */
final class ExpressionCompiler {
    private final Assembly asm;
    private final DataSection data;
    private final Annotations annotations;

    private final Map<String, ClassLayout> classes;

    ExpressionCompiler(Assembly asm, DataSection data, Annotations annotations,
            Map<String, ClassLayout> classes) {
        this.classes = classes;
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
            case CallExpr call -> {
                String name = call.function().name();
                if (classes.containsKey(name)) {
                    construct(name, frame);
                } else {
                    call(call, frame);
                }
            }
            case MemberExpr member -> {
                compileObject(member, frame);
                asm.emit("lw a0, %d(a0)", attributeOffset(member));
            }
            case MethodCallExpr call -> methodCall(call, frame);
            case ListExpr list -> list(list, frame);
            case IndexExpr element -> index(element, frame);
        }
    }

    /** The declared type of a variable. */
    ValueType variableType(String name, Frame frame) {
        return switch (frame.scope().lookup(name)) {
            case Binding.Global global -> global.type();
            case Binding.Local local -> local.type();
            case Binding.Function ignored -> throw new IllegalStateException(name);
        };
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
        ValueType operands = typeOf(binary.left());
        compile(binary.left(), frame);
        if (operator.equals("+") && !operands.equals(ValueType.INT)
                && !operands.equals(ValueType.STR)) {
            concatenateLists(binary, frame);
            return;
        }
        asm.push("a0");
        compile(binary.right(), frame);
        asm.pop("t1");
        // Now t1 is the left operand and a0 the right one.
        if (operands.equals(ValueType.STR) && !operator.equals("is")) {
            stringOperation(operator);
            return;
        }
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

    private void stringOperation(String operator) {
        asm.emit("mv a1, a0");
        asm.emit("mv a0, t1");
        if (operator.equals("+")) {
            asm.emit("jal ra, str_concat");
        } else {
            asm.emit("jal ra, str_equals");
            if (operator.equals("!=")) {
                asm.emit("seqz a0, a0");
            }
        }
    }

    /** The left list is in {@code a0}. */
    private void concatenateLists(BinaryExpr binary, Frame frame) {
        ValueType result = typeOf(binary);
        boxElements(typeOf(binary.left()), result);
        asm.push("a0");
        compile(binary.right(), frame);
        boxElements(typeOf(binary.right()), result);
        asm.emit("mv a1, a0");
        asm.pop("a0");
        asm.emit("jal ra, list_concat");
    }

    /**
     * {@code [int] + [str]} is an {@code [object]}, so the numbers of the first
     * list have to be wrapped into objects.
     */
    private void boxElements(ValueType list, ValueType result) {
        if (!(list instanceof ListValueType from) || !(result instanceof ListValueType to)
                || from.elementType().equals(to.elementType())) {
            return;
        }
        if (from.elementType().equals(ValueType.INT)) {
            asm.emit("la a1, box_int");
            asm.emit("jal ra, box_list");
        } else if (from.elementType().equals(ValueType.BOOL)) {
            asm.emit("la a1, box_bool");
            asm.emit("jal ra, box_list");
        }
    }

    private void list(ListExpr list, Frame frame) {
        // The type of [] is <Empty>, which has no element type, but also no elements.
        ValueType element = typeOf(list) instanceof ListValueType type
                ? type.elementType() : ValueType.OBJECT;
        for (Expr item : list.elements()) {
            compileAs(item, element, frame);
            asm.push("a0");
        }
        int length = list.elements().size();
        asm.emit("la a0, $list$prototype");
        asm.emit("li a1, %d", 4 + length);
        asm.emit("jal ra, alloc2");
        asm.emit("li t0, %d", length);
        asm.emit("sw t0, 12(a0)");
        // Pop the elements into the list, starting with the last one.
        asm.emit("li t1, %d", 16 + 4 * length);
        asm.emit("add t1, a0, t1");
        for (int i = 0; i < length; i++) {
            asm.emit("addi t1, t1, -4");
            asm.pop("t0");
            asm.emit("sw t0, 0(t1)");
        }
    }

    private void index(IndexExpr element, Frame frame) {
        compile(element.list(), frame);
        asm.push("a0");
        compile(element.index(), frame);
        if (typeOf(element.list()).equals(ValueType.STR)) {
            asm.emit("mv a1, a0");
            asm.pop("a0");
            asm.emit("jal ra, str_char");
        } else {
            asm.pop("t1");
            elementAddress("t1", "a0");
            asm.emit("lw a0, 16(t1)");
        }
    }

    /**
     * Checks an access to a list and moves {@code list} forward so that the
     * element is at offset 16 from it.
     */
    void elementAddress(String list, String index) {
        asm.jumpIfZero(list, "error_none");
        String inside = asm.newLabel();
        asm.emit("lw t2, 12(%s)", list);
        // Unsigned, so that a negative index is too large as well.
        asm.emit("bltu %s, t2, %s", index, inside);
        asm.emit("j error_index");
        asm.label(inside);
        asm.emit("slli t2, %s, 2", index);
        asm.emit("add %s, %s, t2", list, list);
    }

    // RISC-V rounds towards zero, Python towards minus infinity. The two differ
    // when there is a remainder and the operands have opposite signs.

    private void floorDivide() {
        asm.jumpIfZero("a0", "error_division");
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
        asm.jumpIfZero("a0", "error_division");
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

    /** Leaves the object of a member access in {@code a0}, having checked for None. */
    void compileObject(MemberExpr member, Frame frame) {
        compileAs(member.object(), ValueType.OBJECT, frame);
        asm.jumpIfZero("a0", "error_none");
    }

    int attributeOffset(MemberExpr member) {
        return layout(member.object()).attributeOffset(member.member().name());
    }

    private ClassLayout layout(Expr object) {
        return classes.get(((ClassValueType) typeOf(object)).className());
    }

    /** {@code C()}: copy the prototype, then run {@code __init__} on the copy. */
    private void construct(String name, Frame frame) {
        switch (name) {
            case "int", "bool" -> asm.emit("li a0, 0");
            case "str" -> asm.emit("la a0, %s", data.string(""));
            default -> {
                asm.emit("la a0, %s", classes.get(name).prototype());
                asm.emit("jal ra, alloc");
                asm.push("a0");
                invoke(0, classes.get(name).methodOffset("__init__"));
                asm.pop("a0");
            }
        }
    }

    /** The object is evaluated and checked before any argument is. */
    private void methodCall(MethodCallExpr call, Frame frame) {
        MemberExpr method = call.method();
        ClassLayout layout = layout(method.object());
        String name = method.member().name();
        Binding.Function function = layout.method(name);

        compileObject(method, frame);
        asm.push("a0");
        for (int i = 0; i < call.args().size(); i++) {
            // The first parameter is the object itself.
            compileAs(call.args().get(i), function.type().parameters().get(i + 1), frame);
            asm.push("a0");
        }
        invoke(call.args().size(), layout.methodOffset(name));
        asm.emit("addi sp, sp, %d", 4 * (call.args().size() + 1));
    }

    /**
     * Calls a method through the dispatch table of the object that is on the
     * stack below {@code arguments} arguments.
     */
    private void invoke(int arguments, int methodOffset) {
        asm.emit("lw t0, %d(sp)", 4 * arguments);
        asm.emit("lw t0, 8(t0)");
        asm.emit("lw t0, %d(t0)", methodOffset);
        asm.emit("jalr ra, t0, 0");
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
