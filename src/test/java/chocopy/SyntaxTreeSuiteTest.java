package chocopy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import chocopy.json.AstJson;
import chocopy.parser.Parser;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/** {@code x.py} must parse to the tree stored in {@code x.py.ast}. */
class SyntaxTreeSuiteTest {

    @TestFactory
    Stream<DynamicTest> syntaxTrees() {
        return Suite.tests(".ast", SyntaxTreeSuiteTest::check);
    }

    private static void check(Path program) {
        try {
            JsonNode expected = Suite.JSON.readTree(Path.of(program + ".ast").toFile());
            JsonNode actual = Suite.JSON.readTree(
                    AstJson.write(Parser.parse(Suite.source(program))));
            // For broken programs only the errors matter: recovery is implementation specific.
            if (!expected.get("errors").get("errors").isEmpty()) {
                expected = expected.get("errors");
                actual = actual.get("errors");
            }
            assertEquals(expected, actual);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
