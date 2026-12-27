package chocopy.codegen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Calls, locals and nested scopes. */
class FunctionsTest {
    private static void assertPrints(String expected, String source) {
        assertEquals(expected, Machine.run(source));
    }

    @Test
    void passesArgumentsInOrderAndReturnsAValue() {
        assertPrints("7\n",
                """
                def subtract(a: int, b: int) -> int:
                    return a - b

                print(subtract(10, 3))
                """);
    }

    @Test
    void recursesWithFreshLocalsEachTime() {
        assertPrints("120\n",
                """
                def factorial(n: int) -> int:
                    result: int = 1
                    if n > 1:
                        result = n * factorial(n - 1)
                    return result

                print(factorial(5))
                """);
    }

    @Test
    void globalsNeedADeclarationToBeAssigned() {
        assertPrints("1\n2\n",
                """
                x: int = 1
                def read() -> int:
                    return x
                def write():
                    global x
                    x = 2
                print(read())
                write()
                print(x)
                """);
    }

    @Test
    void nestedFunctionsReachTheVariablesAroundThem() {
        assertPrints("18\n111\n",
                """
                def outer(a: int) -> int:
                    total: int = 0
                    def middle(b: int):
                        def inner(c: int):
                            nonlocal total
                            total = total + a + b + c
                        inner(1)
                        if b > 0:
                            middle(b - 1)
                    middle(1)
                    print(a + total + 100 - 100)
                    return total

                print(outer(5) + 98)
                """);
    }

    @Test
    void returnsNoneOrAWrappedNumber() {
        assertPrints("True\n3\n",
                """
                def nothing() -> object:
                    pass
                def three() -> object:
                    return 3
                print(nothing() is None)
                print(three())
                """);
    }
}
