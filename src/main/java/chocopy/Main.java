package chocopy;

import chocopy.ast.Node.CompilerError;
import chocopy.ast.Program;
import chocopy.json.AstJson;
import chocopy.parser.Parser;
import chocopy.semantic.SemanticAnalyzer;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Command line entry point: {@code java -jar chocopy.jar check program.py}. */
public final class Main {
    private static final String USAGE = """
            usage: java -jar chocopy.jar <command> <file>
              ast    parse the program and print its syntax tree as JSON
              check  also run semantic analysis and print the typed tree""";

    private Main() {
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    /**
     * Runs one command.
     *
     * @return 0 on success, 1 if the program has errors, 2 for a usage or I/O problem
     */
    static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length != 2 || !args[0].equals("ast") && !args[0].equals("check")) {
            err.println(USAGE);
            return 2;
        }
        String source;
        try {
            // Latin-1 accepts any byte; the lexer rejects what is not ASCII.
            source = Files.readString(Path.of(args[1]), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            err.println("cannot read " + args[1]);
            return 2;
        }

        Program program = Parser.parse(source);
        // A tree with syntax errors is incomplete, so it is not analysed.
        if (args[0].equals("check") && program.errors().errors().isEmpty()) {
            SemanticAnalyzer.Result result = SemanticAnalyzer.analyze(program);
            program = result.program();
            out.print(AstJson.write(program, result.annotations()));
        } else {
            out.print(AstJson.write(program));
        }
        for (CompilerError error : program.errors().errors()) {
            err.printf("%s:%d:%d: %s%n", args[1], error.location().firstLine(),
                    error.location().firstColumn(), error.message());
        }
        return program.errors().errors().isEmpty() ? 0 : 1;
    }
}
