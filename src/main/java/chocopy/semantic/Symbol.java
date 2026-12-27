package chocopy.semantic;

import chocopy.types.FuncType;
import chocopy.types.ValueType;

/**
 * What a name stands for. {@code global} and {@code nonlocal} make two scopes
 * share one Variable, so symbols are compared by identity.
 */
sealed interface Symbol {

    record Variable(ValueType type) implements Symbol {
    }

    record Function(FuncType type) implements Symbol {
    }

    record ClassName(ClassInfo info) implements Symbol {
    }
}
