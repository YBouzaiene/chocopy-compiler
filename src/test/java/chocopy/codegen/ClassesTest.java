package chocopy.codegen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Objects, attributes, methods and inheritance. */
class ClassesTest {
    private static void assertPrints(String expected, String source) {
        assertEquals(expected, Machine.run(source));
    }

    @Test
    void newObjectsStartWithTheDeclaredValuesAndRunInit() {
        assertPrints("7\nhi\nTrue\n1\n",
                """
                class Box(object):
                    size: int = 7
                    label: str = "hi"
                    ready: bool = False
                    boxed: object = 1

                    def __init__(self: Box):
                        self.ready = True

                b: Box = None
                b = Box()
                print(b.size)
                print(b.label)
                print(b.ready)
                print(b.boxed)
                """);
    }

    @Test
    void overriddenMethodsAreChosenByTheObjectAtRunTime() {
        assertPrints("...\nWoof\nWoof\n3\n",
                """
                class Animal(object):
                    legs: int = 3

                    def sound(self: Animal) -> str:
                        return "..."

                    def speak(self: Animal):
                        print(self.sound())

                class Dog(Animal):
                    def sound(self: Dog) -> str:
                        return "Woof"

                a: Animal = None
                a = Animal()
                a.speak()
                a = Dog()
                a.speak()
                print(a.sound())
                print(a.legs)
                """);
    }

    @Test
    void assignsTheRightHandSideBeforeTheTargetObject() {
        assertPrints("value\ntarget\n5\n5\n",
                """
                class Cell(object):
                    value: int = 0

                cell: Cell = None
                other: Cell = None

                def value() -> int:
                    print("value")
                    return 5

                def target() -> Cell:
                    print("target")
                    return cell

                cell = Cell()
                other = Cell()
                target().value = other.value = value()
                print(cell.value)
                print(other.value)
                """);
    }

    @Test
    void checksTheObjectBeforeEvaluatingArguments() {
        assertPrints("Operation on None\nExited with error code 4\n",
                """
                class A(object):
                    def take(self: A, x: int):
                        pass

                def noisy() -> int:
                    print("evaluated")
                    return 1

                a: A = None
                a.take(noisy())
                """);
    }
}
