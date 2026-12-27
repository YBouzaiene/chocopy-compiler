package chocopy.codegen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import chocopy.Suite;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Runs compiled programs and compares what they print. The expected output of
 * {@code x.py} is in {@code x.py.out} (or {@code x.py.ast.typed.s.result}), and
 * {@code x.py.in} holds its input, if it reads any.
 */
class ExecutionSuiteTest {
    @TestFactory
    Stream<DynamicTest> programsPrintTheExpectedOutput() {
        return Stream.of(".out", ".ast.typed.s.result")
                .flatMap(suffix -> Suite.tests(suffix, program -> check(program, suffix)));
    }

    private static void check(Path program, String suffix) {
        Path input = Path.of(program + ".in");
        String stdin = Files.exists(input) ? Suite.source(input) : "";
        String expected = Suite.source(Path.of(program + suffix)).stripTrailing();
        String actual;
        try {
            actual = Machine.run(Suite.source(program), stdin).stripTrailing();
        } catch (Throwable e) {
            throw new AssertionError(program + ": " + e, e);
        }
        assertEquals(expected, actual, program.toString());
    }
}
