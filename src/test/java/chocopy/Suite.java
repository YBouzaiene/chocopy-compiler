package chocopy;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicTest;

/**
 * Finds programs with an expected output next to them: in {@code examples/} and,
 * when {@code -Dsuite=<dir>} is given, everywhere below that directory.
 */
public final class Suite {
    public static final ObjectMapper JSON = new ObjectMapper();

    private Suite() {
    }

    /** One test per program {@code x.py} that has a file {@code x.py<suffix>}. */
    public static Stream<DynamicTest> tests(String suffix, Consumer<Path> check) {
        return programs(suffix).stream()
                .map(program -> DynamicTest.dynamicTest(
                        program.toString(), () -> check.accept(program)));
    }

    public static List<Path> programs(String suffix) {
        List<Path> roots = new ArrayList<>(List.of(Path.of("examples")));
        String suite = System.getProperty("suite", "");
        if (!suite.isEmpty()) {
            roots.add(Path.of(suite));
        }
        List<Path> programs = new ArrayList<>();
        for (Path root : roots) {
            try (Stream<Path> files = Files.walk(root)) {
                files.filter(file -> file.toString().endsWith(".py"))
                        .filter(file -> !file.getFileName().toString().startsWith("._"))
                        .filter(file -> Files.exists(Path.of(file + suffix)))
                        .sorted()
                        .forEach(programs::add);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return programs;
    }

    public static String source(Path program) {
        try {
            return Files.readString(program, StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
