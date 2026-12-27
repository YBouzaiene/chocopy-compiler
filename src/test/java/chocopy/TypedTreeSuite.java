package chocopy;

import chocopy.json.AstJson;
import chocopy.parser.Parser;
import chocopy.semantic.SemanticAnalyzer;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Reads expected typed trees ({@code x.py.ast.typed}) and produces actual ones. */
final class TypedTreeSuite {
    static final String SUFFIX = ".ast.typed";

    private TypedTreeSuite() {
    }

    static JsonNode expected(Path program) {
        try {
            return Suite.JSON.readTree(Path.of(program + SUFFIX).toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static JsonNode actual(Path program) {
        SemanticAnalyzer.Result result =
                SemanticAnalyzer.analyze(Parser.parse(Suite.source(program)));
        try {
            return Suite.JSON.readTree(AstJson.write(result.program(), result.annotations()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static boolean hasErrors(JsonNode tree) {
        return !tree.get("errors").get("errors").isEmpty();
    }

    /** "line:column message" of every error, sorted: their order does not matter. */
    static List<String> errors(JsonNode tree) {
        List<String> errors = new ArrayList<>();
        for (JsonNode error : tree.get("errors").get("errors")) {
            errors.add(error.get("location").get(0) + ":" + error.get("location").get(1)
                    + " " + error.get("message").asText());
        }
        errors.sort(null);
        return errors;
    }
}
