package chocopy.codegen;

import chocopy.ast.Declaration;
import chocopy.ast.Declaration.FuncDef;
import chocopy.ast.Declaration.GlobalDecl;
import chocopy.ast.Declaration.VarDef;
import chocopy.ast.Node.TypedVar;
import chocopy.types.FuncType;
import chocopy.types.ValueType;

import java.util.ArrayList;
import java.util.List;

/**
 * Emits the code of functions and methods.
 *
 * <p>Stack frame, as seen from the frame pointer:
 * <pre>
 *   fp + 4n      static link (nested functions only)
 *   fp + 4(n-1)  first argument
 *   fp + 0       last argument
 *   fp - 4       return address
 *   fp - 8       caller's frame pointer
 *   fp - 12      first local variable, the others below it
 * </pre>
 */
final class FunctionCompiler {
    private final Assembly asm;
    private final DataSection data;
    private final StatementCompiler statements;
    private final Scope globals;

    FunctionCompiler(Assembly asm, DataSection data, StatementCompiler statements,
            Scope globals) {
        this.asm = asm;
        this.data = data;
        this.statements = statements;
        this.globals = globals;
    }

    /** The binding of a function declared at the given depth under a qualified name. */
    static Binding.Function binding(FuncDef function, String name, int depth) {
        List<ValueType> parameters = function.params().stream()
                .map(parameter -> Types.of(parameter.type()))
                .toList();
        FuncType type = new FuncType(parameters, Types.of(function.returnType()));
        return new Binding.Function("$" + name, depth, type);
    }

    /**
     * Emits a function and then the functions nested in it.
     *
     * @param name          the qualified name, such as {@code outer.inner}
     * @param enclosing     the scope the function is declared in
     * @param outerCounts   parameter counts of the functions around it
     */
    void compile(FuncDef function, String name, Scope enclosing, List<Integer> outerCounts) {
        int depth = outerCounts.size() + 1;
        List<Integer> counts = new ArrayList<>(outerCounts);
        counts.add(function.params().size());

        Scope scope = new Scope(enclosing);
        int parameters = function.params().size();
        for (int i = 0; i < parameters; i++) {
            TypedVar parameter = function.params().get(i);
            scope.bind(parameter.identifier().name(), new Binding.Local(
                    depth, 4 * (parameters - 1 - i), Types.of(parameter.type())));
        }
        List<VarDef> locals = new ArrayList<>();
        List<FuncDef> nested = new ArrayList<>();
        for (Declaration declaration : function.declarations()) {
            switch (declaration) {
                case VarDef variable -> {
                    scope.bind(variable.var().identifier().name(), new Binding.Local(
                            depth, localOffset(locals.size()),
                            Types.of(variable.var().type())));
                    locals.add(variable);
                }
                case FuncDef inner -> {
                    scope.bind(inner.name().name(),
                            binding(inner, name + "." + inner.name().name(), depth + 1));
                    nested.add(inner);
                }
                case GlobalDecl global -> scope.bind(global.variable().name(),
                        globals.lookup(global.variable().name()));
                // A nonlocal name is found in the enclosing scope anyway.
                default -> { }
            }
        }

        String epilogue = asm.newLabel();
        Frame frame = new Frame(scope, depth, counts, Types.of(function.returnType()), epilogue);
        prologue("$" + name, locals);
        statements.compile(function.statements(), frame);
        asm.emit("li a0, 0");   // reached without a return statement: None
        asm.label(epilogue);
        asm.emit("lw ra, -4(fp)");
        asm.emit("lw t0, -8(fp)");
        asm.emit("mv sp, fp");
        asm.emit("mv fp, t0");
        asm.emit("jr ra");

        for (FuncDef inner : nested) {
            compile(inner, name + "." + inner.name().name(), scope, counts);
        }
    }

    private static int localOffset(int index) {
        return -12 - 4 * index;
    }

    private void prologue(String label, List<VarDef> locals) {
        int size = 8 + 4 * locals.size();
        asm.line(".globl " + label);
        asm.label(label);
        asm.emit("addi sp, sp, -%d", size);
        asm.emit("sw ra, %d(sp)", size - 4);
        asm.emit("sw fp, %d(sp)", size - 8);
        asm.emit("addi fp, sp, %d", size);
        for (int i = 0; i < locals.size(); i++) {
            VarDef variable = locals.get(i);
            String word = data.word(variable.value(), Types.of(variable.var().type()));
            // The word is a number or the label of a constant object.
            asm.emit("%s a0, %s", Character.isLetter(word.charAt(0)) ? "la" : "li", word);
            asm.emit("sw a0, %d(fp)", localOffset(i));
        }
    }
}
