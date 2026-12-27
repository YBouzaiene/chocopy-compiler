package chocopy.codegen;

import chocopy.ast.Declaration;
import chocopy.ast.Declaration.FuncDef;
import chocopy.ast.Declaration.VarDef;
import chocopy.ast.Program;
import chocopy.semantic.Annotations;
import chocopy.types.FuncType;
import chocopy.types.ValueType;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Translates an analysed, error-free program into RISC-V (RV32IM) assembly for
 * the Venus simulator.
 *
 * <p>The output is self-contained: data, the top-level statements as
 * {@code main}, and the runtime routines from {@code runtime.s}.
 */
public final class CodeGenerator {
    private final DataSection data = new DataSection();
    private final Assembly text = new Assembly();
    private final ExpressionCompiler expressions;
    private final StatementCompiler statements;
    private final Scope globals = new Scope(null);

    private CodeGenerator(Annotations annotations) {
        expressions = new ExpressionCompiler(text, data, annotations);
        statements = new StatementCompiler(text, expressions);
    }

    public static String generate(Program program, Annotations annotations) {
        return new CodeGenerator(annotations).program(program);
    }

    private String program(Program program) {
        predefined();
        List<FuncDef> functions = new ArrayList<>();
        for (Declaration declaration : program.declarations()) {
            switch (declaration) {
                case VarDef variable -> global(variable);
                case FuncDef function -> {
                    String name = function.name().name();
                    globals.bind(name, FunctionCompiler.binding(function, name, 1));
                    functions.add(function);
                }
                default -> throw new UnsupportedOperationException(
                        declaration.getClass().getSimpleName());
            }
        }

        text.line(".text");
        text.line(".globl main");
        text.label("main");
        text.emit("jal ra, init_heap");
        statements.compile(program.statements(), Frame.topLevel(globals));
        text.emit("li a0, 10");
        text.emit("ecall");
        FunctionCompiler compiler = new FunctionCompiler(text, data, statements, globals);
        for (FuncDef function : functions) {
            compiler.compile(function, function.name().name(), globals, List.of());
        }

        // The heap starts after all data, so its label has to come last.
        return data.toString() + text + runtime() + ".data\n.align 2\nheap_start:\n";
    }

    private void global(VarDef variable) {
        String name = variable.var().identifier().name();
        ValueType type = Types.of(variable.var().type());
        String label = "$" + name;
        globals.bind(name, new Binding.Global(label, type));
        data.words(label, List.of(data.word(variable.value(), type)));
    }

    /** Built-in functions and the prototypes of the built-in classes. */
    private void predefined() {
        builtin("print", List.of(ValueType.OBJECT), ValueType.NONE);
        builtin("input", List.of(), ValueType.STR);
        builtin("len", List.of(ValueType.OBJECT), ValueType.INT);

        for (String name : List.of("object", "int", "bool", "str")) {
            data.words("$" + name + "$dispatchTable", List.of("$object.__init__"));
        }
        prototype("$object$prototype", DataSection.OBJECT_TAG, "$object$dispatchTable");
        prototype("$int$prototype", DataSection.INT_TAG, "$int$dispatchTable", "0");
        prototype("$bool$prototype", DataSection.BOOL_TAG, "$bool$dispatchTable", "0");
        prototype("$str$prototype", DataSection.STR_TAG, "$str$dispatchTable", "0", "0");
        prototype("$list$prototype", DataSection.LIST_TAG, "$object$dispatchTable", "0");
        data.words("true_object", List.of("" + DataSection.BOOL_TAG, "4",
                "$bool$dispatchTable", "1"));
        data.words("false_object", List.of("" + DataSection.BOOL_TAG, "4",
                "$bool$dispatchTable", "0"));
    }

    private void builtin(String name, List<ValueType> parameters, ValueType result) {
        globals.bind(name,
                new Binding.Function("$" + name, 1, new FuncType(parameters, result)));
    }

    /** An object header (type tag, size in words, dispatch table) and attributes. */
    private void prototype(String label, int tag, String dispatchTable, String... attributes) {
        List<String> words = new ArrayList<>(
                List.of("" + tag, "" + (3 + attributes.length), dispatchTable));
        words.addAll(List.of(attributes));
        data.words(label, words);
    }

    private static String runtime() {
        try (InputStream in = CodeGenerator.class.getResourceAsStream("/chocopy/runtime.s")) {
            return new String(in.readAllBytes(), StandardCharsets.US_ASCII);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
