package chocopy.semantic;

import static chocopy.semantic.Check.errors;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

/** One test per rule of the declaration pass. */
class DeclarationTest {

    @Test
    void rejectsDuplicateNames() {
        assertEquals(List.of(
                        "2: Duplicate declaration of identifier in same scope: x",
                        "3: Duplicate declaration of identifier in same scope: print",
                        "4: Duplicate declaration of identifier in same scope: y"),
                errors("x:int = 0\nx:int = 0\nprint:int = 0\ndef f(y:int, y:str):\n    pass\n"));
    }

    @Test
    void rejectsShadowingAClass() {
        assertEquals(List.of("1: Cannot shadow class name: int",
                        "2: Cannot shadow class name: str"),
                errors("def f(int:int):\n    str:int = 0\n    pass\n"));
    }

    @Test
    void checksGlobalAndNonlocal() {
        assertEquals(List.of("3: Not a global variable: f", "4: Not a nonlocal variable: x"),
                errors("x:int = 0\ndef f():\n    global f\n    nonlocal x\n    pass\n"));
    }

    @Test
    void doesNotPassAGlobalOnAsNonlocal() {
        assertEquals(List.of("5: Not a nonlocal variable: x"),
                errors("x:int = 0\ndef f():\n    global x\n    def g():\n        nonlocal x\n"
                        + "        pass\n    pass\n"));
    }

    @Test
    void checksSuperClasses() {
        assertEquals(List.of("1: Super-class not defined: B",
                        "3: Cannot extend special class: int",
                        "6: Super-class must be a class: x"),
                errors("class A(B):\n    pass\nclass B(int):\n    pass\nx:int = 0\n"
                        + "class C(x):\n    pass\n"));
    }

    @Test
    void forbidsRedefiningAnInheritedMember() {
        assertEquals(List.of("5: Cannot re-define attribute: x",
                        "6: Cannot re-define attribute: y"),
                errors("class A(object):\n    x:int = 0\n    y:int = 0\nclass B(A):\n"
                        + "    x:int = 0\n    def y(self:B):\n        pass\n"));
    }

    @Test
    void requiresASelfParameter() {
        String message = "First parameter of the following method must be of the enclosing class: ";
        assertEquals(List.of("2: " + message + "f", "4: " + message + "g"),
                errors("class A(object):\n    def f():\n        pass\n    def g(x:int):\n"
                        + "        pass\n"));
    }

    @Test
    void requiresOverridesToKeepTheSignature() {
        assertEquals(List.of("5: Method overridden with different type signature: f"),
                errors("class A(object):\n    def f(self:A):\n        pass\nclass B(A):\n"
                        + "    def f(self:B) -> int:\n        return 1\n"));
    }

    @Test
    void requiresAReturnOnEveryPath() {
        assertEquals(List.of(
                        "1: All paths in this function/method must have a return statement: f"),
                errors("def f(x:int) -> int:\n    while x > 0:\n        return 1\n"
                        + "def g(x:int) -> int:\n    if x > 0:\n        return 1\n"
                        + "    else:\n        return 2\n"
                        + "def h() -> object:\n    pass\n"));
    }

    @Test
    void rejectsReturnAtTopLevel() {
        assertEquals(List.of("2: Return statement cannot appear at the top level"),
                errors("if True:\n    return\n"));
    }

    @Test
    void stillChecksTypesAfterATopLevelReturn() {
        assertEquals(List.of("1: Return statement cannot appear at the top level",
                        "2: Cannot apply operator `-` on type `str`"),
                errors("return 1\n-\"\"\n"));
    }

    @Test
    void checksTypeAnnotations() {
        assertEquals(List.of("1: Invalid type annotation; there is no class named: A"),
                errors("x:[[A]] = None\ny:\"B\" = None\nclass B(object):\n    pass\n"));
    }

    @Test
    void skipsTypeCheckingWhenDeclarationsAreBroken() {
        assertEquals(List.of("2: Duplicate declaration of identifier in same scope: x"),
                errors("x:int = True\nx:int = 0\nprint(1 + \"\")\n"));
    }
}
