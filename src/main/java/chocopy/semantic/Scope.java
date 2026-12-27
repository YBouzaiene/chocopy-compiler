package chocopy.semantic;

import java.util.HashMap;
import java.util.Map;

/** The names declared in the program or in one function, linked to the enclosing scope. */
final class Scope {
    private final Scope parent;
    private final Map<String, Symbol> symbols = new HashMap<>();

    Scope(Scope parent) {
        this.parent = parent;
    }

    Scope parent() {
        return parent;
    }

    void declare(String name, Symbol symbol) {
        symbols.put(name, symbol);
    }

    /** The symbol declared in this very scope, or null. */
    Symbol own(String name) {
        return symbols.get(name);
    }

    /** The symbol visible from this scope, or null. */
    Symbol lookup(String name) {
        Symbol symbol = symbols.get(name);
        return symbol != null || parent == null ? symbol : parent.lookup(name);
    }
}
