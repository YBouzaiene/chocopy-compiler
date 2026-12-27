package chocopy.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chocopy.ast.Declaration.ClassDef;
import chocopy.ast.Declaration.FuncDef;
import chocopy.ast.Expr;
import chocopy.ast.Expr.BinaryExpr;
import chocopy.ast.Expr.CallExpr;
import chocopy.ast.Expr.IfExpr;
import chocopy.ast.Expr.MethodCallExpr;
import chocopy.ast.Expr.UnaryExpr;
import chocopy.ast.Location;
import chocopy.ast.Program;
import chocopy.ast.Stmt.AssignStmt;
import chocopy.ast.Stmt.ExprStmt;
import chocopy.ast.Stmt.IfStmt;
import chocopy.ast.Stmt.ReturnStmt;
import chocopy.ast.TypeAnnotation.ClassType;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ParserTest {

    private static Program parseValid(String source) {
        Program program = Parser.parse(source);
        assertEquals(List.of(), program.errors().errors(), source);
        return program;
    }

    private static Expr expression(String source) {
        return assertInstanceOf(ExprStmt.class, parseValid(source).statements().get(0)).expr();
    }

    /** "line:column" of every syntax error. */
    private static List<String> errorPositions(String source) {
        return Parser.parse(source).errors().errors().stream()
                .map(e -> e.location().firstLine() + ":" + e.location().firstColumn())
                .toList();
    }

    @Test
    void bindsMultiplicationTighterThanAddition() {
        BinaryExpr sum = assertInstanceOf(BinaryExpr.class, expression("1 + 2 * 3"));
        assertEquals("+", sum.operator());
        assertEquals("*", assertInstanceOf(BinaryExpr.class, sum.right()).operator());
    }

    @Test
    void associatesSubtractionToTheLeft() {
        BinaryExpr outer = assertInstanceOf(BinaryExpr.class, expression("1 - 2 - 3"));
        assertInstanceOf(BinaryExpr.class, outer.left());
    }

    @Test
    void appliesNotAfterComparison() {
        UnaryExpr not = assertInstanceOf(UnaryExpr.class, expression("not a == b"));
        assertInstanceOf(BinaryExpr.class, not.operand());
    }

    @Test
    void associatesConditionalExpressionsToTheRight() {
        IfExpr outer = assertInstanceOf(IfExpr.class, expression("a if b else c if d else e"));
        assertInstanceOf(IfExpr.class, outer.elseExpr());
    }

    @Test
    void separatesMethodCallsFromFunctionCalls() {
        assertInstanceOf(CallExpr.class, expression("f(1)"));
        assertInstanceOf(MethodCallExpr.class, expression("a.b.f(1)"));
    }

    @Test
    void letsAnEnclosingNodeStartAtTheParenthesis() {
        BinaryExpr product = assertInstanceOf(BinaryExpr.class, expression("(1 + 2) * 3"));
        assertEquals(new Location(1, 1, 1, 11), product.location());
        assertEquals(new Location(1, 2, 1, 6), product.left().location());
    }

    @Test
    void collectsEveryTargetOfAChainedAssignment() {
        AssignStmt assign = assertInstanceOf(AssignStmt.class,
                parseValid("a = b[0] = c.d = 1\n").statements().get(0));
        assertEquals(3, assign.targets().size());
    }

    @Test
    void nestsElifInsideElse() {
        IfStmt outer = assertInstanceOf(IfStmt.class, parseValid(
                "if a:\n    pass\nelif b:\n    pass\nelse:\n    c\n").statements().get(0));
        assertTrue(outer.thenBody().isEmpty());
        IfStmt inner = assertInstanceOf(IfStmt.class, outer.elseBody().get(0));
        assertEquals(1, inner.elseBody().size());
    }

    @Test
    void parsesClassesAndFunctions() {
        Program program = parseValid("""
                class A(object):
                    x:int = 1
                    def f(self:"A", y:[int]) -> int:
                        nonlocal x
                        return
                """);
        ClassDef classDef = assertInstanceOf(ClassDef.class, program.declarations().get(0));
        FuncDef method = assertInstanceOf(FuncDef.class, classDef.declarations().get(1));
        assertEquals(2, method.params().size());
        assertEquals(1, method.declarations().size());
        assertNull(assertInstanceOf(ReturnStmt.class, method.statements().get(0)).value());
    }

    @Test
    void namesAMissingReturnTypeNone() {
        FuncDef function = assertInstanceOf(FuncDef.class,
                parseValid("def f():\n    pass\n").declarations().get(0));
        assertEquals("<None>", assertInstanceOf(ClassType.class, function.returnType()).className());
    }

    @Test
    void givesAnEmptyProgramNoLocation() {
        assertEquals(Location.NONE, parseValid("# nothing here\n").location());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "a < b < c", "(a) = 1", "f(1)(2)", "f() = 1", "x = [1,]", "x = [1,\n2]",
            "x:int = -1", "if a:\npass", "else:\n    pass", "class A:\n    pass",
            "def f():\n    x:int = 1\n", "def f():\n    pass\n    x:int = 1\n",
            "x = 1\ny:int = 2", "def f():\n    global x\nglobal y"
    })
    void rejectsInvalidPrograms(String source) {
        assertTrue(!errorPositions(source).isEmpty(), source);
    }

    @Test
    void continuesAfterABrokenLine() {
        assertEquals(List.of("1:3", "3:3"), errorPositions("a b\nok\nc d\n"));
    }

    @Test
    void recoversInsideAFunctionBody() {
        Program program = Parser.parse("def f():\n    a b\n    c\nd\n");
        assertEquals(1, program.errors().errors().size());
        assertEquals(1, program.statements().size());
        assertEquals(1, program.declarations().size());
    }

    @Test
    void reportsTheEndOfABlockWhoseHeaderFailed() {
        assertEquals(List.of("1:6", "4:1"), errorPositions("if a b:\n    c\n    d\ne\n"));
    }

    @Test
    void reportsUnexpectedIndentation() {
        assertEquals(List.of("2:1", "3:1"), errorPositions("x = 1\n  y = 2\nz = 3\n"));
    }

    @Test
    void pointsPastAMemberNameThatIsNotDeclared() {
        assertEquals(List.of("2:7"), errorPositions("class A(object):\n    x = 1\n"));
    }

    @Test
    void namesTheOffendingToken() {
        assertEquals("Parse error near token EQ: =",
                Parser.parse("print(x = 1)").errors().errors().get(0).message());
    }
}
