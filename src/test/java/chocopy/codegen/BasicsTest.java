package chocopy.codegen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Literals, globals, operators and control flow. */
class BasicsTest {
    private static void assertPrints(String expected, String source) {
        assertEquals(expected, Machine.run(source));
    }

    @Test
    void printsValuesOfTheBuiltInTypes() {
        assertPrints("-7\nTrue\nFalse\nsay \"hi\" # not a comment\\\n\n",
                """
                print(-7)
                print(True)
                print(False)
                print("say \\"hi\\" # not a comment\\\\")
                print("")
                """);
    }

    @Test
    void divisionAndRemainderRoundTowardsMinusInfinity() {
        assertPrints("3\n-4\n-4\n3\n1\n1\n-1\n-1\n0\n",
                """
                print(7 // 2)
                print(-7 // 2)
                print(7 // -2)
                print(-7 // -2)
                print(7 % 2)
                print(-7 % 2)
                print(7 % -2)
                print(-7 % -2)
                print(-6 % 3)
                """);
    }

    @Test
    void comparesAndCombines() {
        assertPrints("True\nTrue\nFalse\nTrue\nTrue\nFalse\n",
                """
                print(1 < 2)
                print(2 <= 2)
                print(1 > 2)
                print(3 >= 2 and not False)
                print(False or 1 != 2)
                print(True == False)
                """);
    }

    @Test
    void shortCircuitsAndAndOr() {
        assertPrints("False\nTrue\n",
                """
                x: int = 0
                print(False and 1 // x == 0)
                print(True or 1 // x == 0)
                """);
    }

    @Test
    void loopsAndBranches() {
        assertPrints("even\nodd\neven\ndone\n",
                """
                i: int = 0
                while i < 3:
                    if i % 2 == 0:
                        print("even")
                    elif i == 1:
                        print("odd")
                    i = i + 1
                print("done" if i == 3 else "lost")
                """);
    }

    @Test
    void wrapsNumbersStoredAsObjects() {
        assertPrints("1\n2\n2\nTrue\n",
                """
                x: object = 1
                y: object = None
                n: int = 0
                print(x)
                y = n = 2
                print(y)
                print(n)
                x = n == 2
                print(x)
                """);
    }
}
