package chocopy.codegen;

import chocopy.parser.Parser;
import chocopy.semantic.SemanticAnalyzer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;

import venus.assembler.Assembler;
import venus.assembler.AssemblerOutput;
import venus.linker.Linker;
import venus.simulator.Simulator;

/** Compiles a program and runs the result on the Venus simulator. */
final class Machine {
    private static final int STEP_LIMIT = 500_000_000;

    private Machine() {
    }

    // Venus only knows an instruction once the class defining it has been loaded.
    static {
        String names = "Add Addi And Andi Auipc Beq Bge Bgeu Blt Bltu Bne Div Divu Ecall Jal "
                + "Jalr Lb Lbu Lh Lhu Lui Lw Mul Mulh Mulhsu Mulhu Or Ori Rem Remu Sb Sh Sll "
                + "Slli Slt Slti Sltiu Sltu Sra Srai Srl Srli Sub Sw Xor Xori";
        for (String name : names.split(" ")) {
            try {
                Class.forName("venus.riscv.insts." + name + "Kt");
            } catch (ClassNotFoundException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    static String compile(String source) {
        var program = Parser.parse(source);
        if (program.errors().errors().isEmpty()) {
            var result = SemanticAnalyzer.analyze(program);
            program = result.program();
            if (program.errors().errors().isEmpty()) {
                return CodeGenerator.generate(program, result.annotations());
            }
        }
        throw new IllegalArgumentException(program.errors().errors().toString());
    }

    static String run(String source) {
        return run(source, "");
    }

    /** Everything the program printed, given {@code input} on standard input. */
    static String run(String source, String input) {
        return runAssembly(compile(source), input);
    }

    static String runAssembly(String assembly, String input) {
        AssemblerOutput assembled = Assembler.INSTANCE.assemble(assembly);
        if (!assembled.getErrors().isEmpty()) {
            throw new IllegalStateException("assembler: " + assembled.getErrors().get(0));
        }
        Simulator simulator = new Simulator(Linker.INSTANCE.link(List.of(assembled.getProg())));

        // The simulator talks to System.in and System.out.
        InputStream oldIn = System.in;
        PrintStream oldOut = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        System.setIn(new ByteArrayInputStream(input.getBytes(StandardCharsets.US_ASCII)));
        System.setOut(new PrintStream(output));
        try {
            execute(simulator);
        } finally {
            System.setIn(oldIn);
            System.setOut(oldOut);
        }
        return output.toString(StandardCharsets.US_ASCII);
    }

    private static void execute(Simulator simulator) {
        List<?> history = undoHistory(simulator);
        for (int steps = 0; !simulator.isDone(); steps++) {
            if (steps == STEP_LIMIT) {
                throw new IllegalStateException("program did not finish");
            }
            simulator.step();
            // The simulator remembers every step for undo, which would fill the memory.
            if (steps % 1024 == 0) {
                history.clear();
            }
        }
    }

    private static List<?> undoHistory(Simulator simulator) {
        try {
            Field history = Simulator.class.getDeclaredField("history");
            history.setAccessible(true);
            Object value = history.get(simulator);
            for (Field field : value.getClass().getDeclaredFields()) {
                if (List.class.isAssignableFrom(field.getType())) {
                    field.setAccessible(true);
                    return (List<?>) field.get(value);
                }
            }
            throw new IllegalStateException("no undo history found");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
