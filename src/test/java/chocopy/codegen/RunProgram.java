package chocopy.codegen;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Compiles a program and runs it on the simulator, with this process's standard
 * input. Lives with the tests because the simulator is a test dependency.
 */
public final class RunProgram {
    private RunProgram() {
    }

    public static void main(String[] args) throws IOException {
        String source = Files.readString(Path.of(args[0]), StandardCharsets.ISO_8859_1);
        String input = new String(System.in.readAllBytes(), StandardCharsets.ISO_8859_1);
        try {
            try {
            System.out.print(Machine.run(source, input));
        } catch (IllegalArgumentException e) {
            System.err.println(args[0] + " has errors; the check command lists them");
            System.exit(1);
        }
        } catch (IllegalArgumentException e) {
            System.err.println(args[0] + " has errors; the check command lists them");
            System.exit(1);
        }
    }
}
