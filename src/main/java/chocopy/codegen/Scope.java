package chocopy.codegen;

import java.util.HashMap;
import java.util.Map;

/** The bindings declared by the program or one function, linked to the enclosing scope. */
final class Scope {
    private final Scope parent;
    private final Map<String, Binding> bindings = new HashMap<>();

    Scope(Scope parent) {
        this.parent = parent;
    }

    void bind(String name, Binding binding) {
        bindings.put(name, binding);
    }

    Binding lookup(String name) {
        Binding binding = bindings.get(name);
        return binding != null || parent == null ? binding : parent.lookup(name);
    }
}
