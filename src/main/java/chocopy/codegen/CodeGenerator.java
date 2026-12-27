package chocopy.codegen;

import chocopy.ast.Declaration;
import chocopy.ast.Declaration.ClassDef;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
    private final Map<String, ClassLayout> classes = new HashMap<>();

    /** A method waiting to be compiled, with its qualified name. */
    private record Method(FuncDef definition, String name) {
    }

    private CodeGenerator(Annotations annotations) {
        expressions = new ExpressionCompiler(text, data, annotations, classes);
        statements = new StatementCompiler(text, expressions);
    }

    public static String generate(Program program, Annotations annotations) {
        return new CodeGenerator(annotations).program(program);
    }

    private String program(Program program) {
        predefined();
        List<Method> functions = new ArrayList<>();
        for (Declaration declaration : program.declarations()) {
            switch (declaration) {
                case VarDef variable -> global(variable);
                case FuncDef function -> {
                    String name = function.name().name();
                    globals.bind(name, FunctionCompiler.binding(function, name, 1));
                    functions.add(new Method(function, name));
                }
                case ClassDef classDef -> declareClass(classDef, functions);
                // global and nonlocal are only allowed inside functions.
                default -> throw new IllegalStateException(declaration.toString());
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
        for (Method function : functions) {
            compiler.compile(function.definition(), function.name(), globals, List.of());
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

    private void declareClass(ClassDef classDef, List<Method> methods) {
        String name = classDef.name().name();
        ClassLayout layout = classes.get(classDef.superClass().name())
                .subclass(name, DataSection.OBJECT_TAG + classes.size());
        classes.put(name, layout);
        for (Declaration member : classDef.declarations()) {
            if (member instanceof VarDef variable) {
                ValueType type = Types.of(variable.var().type());
                layout.addAttribute(variable.var().identifier().name(), type,
                        data.word(variable.value(), type));
            } else if (member instanceof FuncDef method) {
                String qualified = name + "." + method.name().name();
                layout.addMethod(method.name().name(),
                        FunctionCompiler.binding(method, qualified, 1));
                methods.add(new Method(method, qualified));
            }
        }
        layout.emit(data);
    }

    /** Built-in functions, classes and constant objects. */
    private void predefined() {
        builtin("print", List.of(ValueType.OBJECT), ValueType.NONE);
        builtin("input", List.of(), ValueType.STR);
        builtin("len", List.of(ValueType.OBJECT), ValueType.INT);

        ClassLayout object = ClassLayout.root("object", DataSection.OBJECT_TAG);
        object.addMethod("__init__", new Binding.Function("$object.__init__", 1,
                new FuncType(List.of(ValueType.OBJECT), ValueType.NONE)));
        classes.put("object", object);
        object.emit(data);

        ClassLayout integer = object.subclass("int", DataSection.INT_TAG);
        integer.addAttribute("__int__", ValueType.INT, "0");
        ClassLayout bool = object.subclass("bool", DataSection.BOOL_TAG);
        bool.addAttribute("__bool__", ValueType.BOOL, "0");
        ClassLayout string = object.subclass("str", DataSection.STR_TAG);
        string.addAttribute("__len__", ValueType.INT, "0");
        // The characters of a string follow its length; "" is one word of zero bytes.
        // The characters of a string follow its length; "" is one word of zero bytes.
        string.addAttribute("__str__", ValueType.INT, "0");
        for (ClassLayout layout : List.of(integer, bool, string)) {
            layout.emit(data);
        }
        classes.put("int", integer);
        classes.put("bool", bool);
        classes.put("str", string);

        data.words("$list$prototype", List.of("" + DataSection.LIST_TAG, "4",
                object.dispatchTable(), "0"));
        data.words("true_object", List.of("" + DataSection.BOOL_TAG, "4",
                bool.dispatchTable(), "1"));
        data.words("false_object", List.of("" + DataSection.BOOL_TAG, "4",
                bool.dispatchTable(), "0"));
    }

    private void builtin(String name, List<ValueType> parameters, ValueType result) {
        globals.bind(name,
                new Binding.Function("$" + name, 1, new FuncType(parameters, result)));
    }

    private static String runtime() {
        try (InputStream in = CodeGenerator.class.getResourceAsStream("/chocopy/runtime.s")) {
            return new String(in.readAllBytes(), StandardCharsets.US_ASCII);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
