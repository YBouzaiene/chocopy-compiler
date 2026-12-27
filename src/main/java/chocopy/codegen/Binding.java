package chocopy.codegen;

import chocopy.types.FuncType;
import chocopy.types.ValueType;

/**
 * Where the thing behind a name lives at run time.
 *
 * <p>A depth is a level of function nesting: 1 for global functions and
 * methods, 2 for functions inside those, and so on.
 */
sealed interface Binding {

    record Global(String label, ValueType type) implements Binding {
    }

    /** A parameter or local variable in the frame of a function at {@code depth}. */
    record Local(int depth, int offset, ValueType type) implements Binding {
    }

    record Function(String label, int depth, FuncType type) implements Binding {
    }
}
