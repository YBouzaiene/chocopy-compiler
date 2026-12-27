package chocopy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/** A well-typed program must produce exactly the expected typed tree. */
class ValidProgramSuiteTest {

    @TestFactory
    Stream<DynamicTest> typedTrees() {
        return Suite.programs(TypedTreeSuite.SUFFIX).stream()
                .filter(program -> !TypedTreeSuite.hasErrors(TypedTreeSuite.expected(program)))
                .map(program -> DynamicTest.dynamicTest(program.toString(),
                        () -> assertEquals(TypedTreeSuite.expected(program),
                                TypedTreeSuite.actual(program))));
    }
}
