package chocopy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/** An invalid program must report the expected errors at the expected places. */
class InvalidProgramSuiteTest {

    @TestFactory
    Stream<DynamicTest> errorReports() {
        return Suite.programs(TypedTreeSuite.SUFFIX).stream()
                .filter(program -> TypedTreeSuite.hasErrors(TypedTreeSuite.expected(program)))
                .map(program -> DynamicTest.dynamicTest(program.toString(),
                        () -> assertEquals(
                                TypedTreeSuite.errors(TypedTreeSuite.expected(program)),
                                TypedTreeSuite.errors(TypedTreeSuite.actual(program)))));
    }
}
