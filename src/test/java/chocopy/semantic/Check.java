package chocopy.semantic;

import static org.junit.jupiter.api.Assertions.assertEquals;

import chocopy.ast.Node.CompilerError;
import chocopy.parser.Parser;

import java.util.Comparator;
import java.util.List;

/** Helpers for analysing small programs in tests. */
final class Check {
    private Check() {
    }

    static SemanticAnalyzer.Result analyze(String source) {
        chocopy.ast.Program program = Parser.parse(source);
        assertEquals(List.of(), program.errors().errors(), "test program must parse");
        return SemanticAnalyzer.analyze(program);
    }

    /** "line: message" of every error, in source order. */
    static List<String> errors(String source) {
        return analyze(source).annotations().errors().stream()
                .sorted(Comparator.comparingInt((CompilerError e) -> e.location().firstLine())
                        .thenComparing(CompilerError::message))
                .map(error -> error.location().firstLine() + ": " + error.message())
                .toList();
    }
}
