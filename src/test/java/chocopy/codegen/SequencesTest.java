package chocopy.codegen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Strings, lists, for loops, len and input. */
class SequencesTest {
    private static void assertPrints(String expected, String source) {
        assertEquals(expected, Machine.run(source));
    }

    @Test
    void joinsComparesAndIndexesStrings() {
        assertPrints("Hello, you\n10\no\nTrue\nTrue\n0\n",
                """
                s: str = "Hello, "
                t: str = ""
                t = s + "you"
                print(t)
                print(len(t))
                print(t[4])
                print(t[0] == "H")
                print(t + "" != s)
                print(len("" + ""))
                """);
    }

    @Test
    void buildsReadsAndChangesLists() {
        assertPrints("3\n2\n20\n5\n0\n",
                """
                a: [int] = None
                grid: [[int]] = None
                a = [1, 2, 3]
                print(len(a))
                print(a[1])
                grid = [a, [4]]
                grid[0][1] = 20
                print(a[1])
                print(len(a + [4, 5]))
                print(len([]))
                """);
    }

    @Test
    void wrapsNumbersWhenAListBecomesAListOfObjects() {
        assertPrints("1\nTrue\nx\n",
                """
                mixed: [object] = None
                item: object = None
                mixed = [1] + [True] + ["x"]
                for item in mixed:
                    print(item)
                """);
    }

    @Test
    void loopsOverListsAndStrings() {
        assertPrints("a\nb\n6\nc\n",
                """
                def first(text: str) -> str:
                    c: str = ""
                    for c in text:
                        return c
                    return ""

                c: str = ""
                n: int = 0
                sum: int = 0
                for c in "ab":
                    print(c)
                for n in [1, 2, 3]:
                    sum = sum + n
                print(sum)
                print(first("cd"))
                """);
    }

    @Test
    void readsLinesUntilTheInputEnds() {
        assertEquals("one\n\ntwo\n\n4\n0\n", Machine.run("""
                line: str = ""
                n: int = 0
                line = input()
                while len(line) > 0:
                    print(line)
                    n = len(line)
                    line = input()
                print(n)
                print(len(line))
                """, "one\ntwo\n"));
    }

    @Test
    void stopsOnBadAccesses() {
        assertPrints("Index out of bounds\nExited with error code 3\n",
                "print([1][-1])\n");
        assertPrints("Index out of bounds\nExited with error code 3\n",
                "print(\"ab\"[2])\n");
        assertPrints("Operation on None\nExited with error code 4\n",
                """
                a: [int] = None
                a[0] = 1
                """);
    }
}
