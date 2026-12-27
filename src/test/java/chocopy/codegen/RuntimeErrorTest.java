package chocopy.codegen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Every run-time error has its own message and exit code. */
class RuntimeErrorTest {
    private static void assertFails(String message, int code, String source) {
        assertEquals("before\n" + message + "\nExited with error code " + code + "\n",
                Machine.run("print(\"before\")\n" + source));
    }

    @Test
    void invalidArgument() {
        assertFails("Invalid argument", 1, "print(None)\n");
        assertFails("Invalid argument", 1, "print([1])\n");
        assertFails("Invalid argument", 1, "print(object())\n");
        assertFails("Invalid argument", 1, "len(1)\n");
        assertFails("Invalid argument", 1, "len(None)\n");
    }

    @Test
    void divisionByZero() {
        assertFails("Division by zero", 2, "print(1 // 0)\n");
        assertFails("Division by zero", 2, "print(1 % 0)\n");
    }

    @Test
    void indexOutOfBounds() {
        assertFails("Index out of bounds", 3, "print([1, 2][2])\n");
        assertFails("Index out of bounds", 3, "print(\"\"[0])\n");
    }

    @Test
    void operationOnNone() {
        String declarations = "class A(object):\n    x: int = 0\na: A = None\n"
                + "b: [int] = None\nn: int = 0\n";
        for (String statement : new String[] {
                "print(a.x)", "a.x = 1", "a.__init__()", "print(b[0])", "b = b + [1]",
                "for n in b:\n    pass"}) {
            assertEquals("Operation on None\nExited with error code 4\n",
                    Machine.run(declarations + statement + "\n"), statement);
        }
    }

    @Test
    void outOfMemory() {
        String assembly = Machine.compile("""
                s: str = "x"
                while True:
                    s = s + s
                """);
        // Filling the real 32 MiB takes too long on the simulator, so shrink the heap.
        String small = assembly.replace("li t0, 33554432", "li t0, 4096");
        assertTrue(!small.equals(assembly));
        assertEquals("Out of memory\nExited with error code 5\n",
                Machine.runAssembly(small, ""));
    }
}
