package chocopy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import chocopy.json.AstJson;
import chocopy.parser.Parser;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Compares the compiler's output with expected files: {@code x.py} must produce
 * the tree stored in {@code x.py.ast}.
 *
 * <p>Runs the programs in {@code examples/} and, when {@code -Dsuite=<dir>} is
 * given, every program below that directory too.
 */
class ProgramSuiteTest {
    private static final ObjectMapper JSON = new ObjectMapper();

    @TestFactory
    Stream<DynamicTest> syntaxTrees() throws IOException {
        List<Path> programs = new ArrayList<>(programsWithExpectation(Path.of("examples"), ".ast"));
        String suite = System.getProperty("suite", "");
        if (!suite.isEmpty()) {
            programs.addAll(programsWithExpectation(Path.of(suite), ".ast"));
        }
        return programs.stream().map(program -> DynamicTest.dynamicTest(
                program.toString(), () -> checkSyntaxTree(program)));
    }

    private static List<Path> programsWithExpectation(Path root, String suffix) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files
                    .filter(file -> file.toString().endsWith(".py"))
                    .filter(file -> !file.getFileName().toString().startsWith("._"))
                    .filter(file -> Files.exists(Path.of(file + suffix)))
                    .sorted()
                    .toList();
        }
    }

    private static void checkSyntaxTree(Path program) throws IOException {
        String source = Files.readString(program, StandardCharsets.ISO_8859_1);
        JsonNode expected = JSON.readTree(Path.of(program + ".ast").toFile());
        JsonNode actual = JSON.readTree(AstJson.write(Parser.parse(source)));

        // For broken programs only the errors matter: recovery is implementation specific.
        if (!expected.get("errors").get("errors").isEmpty()) {
            expected = expected.get("errors");
            actual = actual.get("errors");
        }
        assertEquals(expected, actual);
    }
}
