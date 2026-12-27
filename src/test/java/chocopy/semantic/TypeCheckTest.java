package chocopy.semantic;

import static chocopy.semantic.Check.analyze;
import static chocopy.semantic.Check.errors;
import static org.junit.jupiter.api.Assertions.assertEquals;

import chocopy.ast.Stmt.ExprStmt;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Typing rules, mostly checked by the error they produce. */
class TypeCheckTest {

    private static final String PRELUDE = """
            class A(object):
                n:int = 0
                def m(self:A, s:str) -> int:
                    return self.n
            class B(A):
                pass
            class C(A):
                pass
            def f(x:int) -> bool:
                return x > 0
            i:int = 0
            s:str = ""
            l:[int] = None
            a:A = None
            """;

    /** The inferred type of one expression after the declarations above. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            1 + 2                  | int
            s + s                  | str
            l + [1]                | [int]
            l + [True]             | [object]
            s[0]                   | str
            l[0]                   | int
            a.n                    | int
            a.m(s)                 | int
            f(1)                   | bool
            B()                    | B
            None                   | <None>
            []                     | <Empty>
            [None]                 | [<None>]
            [1, None]              | [object]
            [B(), C()]             | [A]
            [[1], []]              | [[int]]
            B() if True else C()   | A
            1 if True else None    | object
            [] if True else l      | [int]
            """)
    void infersTypes(String expression, String type) {
        SemanticAnalyzer.Result result = analyze(PRELUDE + expression + "\n");
        ExprStmt statement = (ExprStmt) result.program().statements().get(0);
        assertEquals(List.of(), result.annotations().errors());
        assertEquals(type, result.annotations().typeOf(statement.expr()).toString());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
            i = s                  | Expected type `int`; got type `str`
            i = None               | Expected type `int`; got type `<None>`
            l = [None]             | Expected type `[int]`; got type `[<None>]`
            -s                     | Cannot apply operator `-` on type `str`
            not i                  | Cannot apply operator `not` on type `int`
            i + s                  | Cannot apply operator `+` on types `int` and `str`
            l == l                 | Cannot apply operator `==` on types `[int]` and `[int]`
            i is i                 | Cannot apply operator `is` on types `int` and `int`
            i and True             | Cannot apply operator `and` on types `int` and `bool`
            i[0]                   | Cannot index into type `int`
            l[s]                   | Index is of non-integer type `str`
            s[0] = s               | `str` is not a list type
            a.z                    | There is no attribute named `z` in class `A`
            a.z()                  | There is no method named `z` in class `A`
            l.z                    | Cannot access member of non-class type `[int]`
            a.m(i)                 | Expected type `str`; got type `int` in parameter 1
            f()                    | Expected 1 arguments; got 0
            f(s)                   | Expected type `int`; got type `str` in parameter 0
            A(1)                   | Expected 0 arguments; got 1
            i()                    | Not a function or class: i
            print(f)               | Not a variable: f
            f = 1                  | Not a variable: f
            print(1 if i else 2)   | Condition expression cannot be of type `int`
            """)
    void reportsTypeErrors(String statement, String message) {
        assertEquals(List.of("15: " + message), errors(PRELUDE + statement + "\n"));
    }

    @Test
    void checksConditionsAndLoops() {
        assertEquals(List.of("2: Condition expression cannot be of type `int`",
                        "4: Condition expression cannot be of type `str`",
                        "6: Cannot iterate over value of type `int`",
                        "8: Expected type `str`; got type `int`",
                        "10: Not a variable: q"),
                errors("s:str = \"\"\nif 1:\n    pass\nwhile s:\n    pass\nfor s in 1:\n    pass\n"
                        + "for s in [1]:\n    pass\nfor q in s:\n    pass\n"));
    }

    @Test
    void checksReturnValues() {
        assertEquals(List.of("2: Expected type `int`; got `None`",
                        "4: Expected type `int`; got type `str`",
                        "6: Expected type `<None>`; got type `int`"),
                errors("def f() -> int:\n    return\ndef g() -> int:\n    return \"\"\n"
                        + "def h():\n    return 1\n"));
    }

    @Test
    void needsADeclarationToAssignAnOuterVariable() {
        assertEquals(List.of("3: Cannot assign to variable that is not explicitly declared "
                        + "in this scope: x"),
                errors("x:int = 0\ndef f():\n    x = 1\ndef g():\n    global x\n    x = 1\n"));
    }

    @Test
    void reportsOneMessagePerAssignmentForTheLeftmostTarget() {
        assertEquals(List.of("3: Expected type `int`; got type `str`", "3: Not a variable: z"),
                errors("x:int = 0\ny:bool = False\nx = y = z = \"\"\n"));
    }

    @Test
    void forbidsMultipleAssignmentOfANoneList() {
        assertEquals(List.of("3: Right-hand side of multiple assignment may not be [<None>]"),
                errors("x:[object] = None\ny:[object] = None\nx = y = [None]\n"));
    }
}
