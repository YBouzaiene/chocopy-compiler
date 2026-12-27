package chocopy.semantic;

import chocopy.types.FuncType;
import chocopy.types.ValueType;
import chocopy.types.ValueType.ClassValueType;
import chocopy.types.ValueType.ListValueType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The class hierarchy and the two relations built on it: assignability and join. */
public final class ClassTable {
    private final Map<String, ClassInfo> classes = new HashMap<>();

    ClassTable() {
        ClassInfo object = add("object", null);
        object.addMethod("__init__",
                new FuncType(List.of(ValueType.OBJECT), ValueType.NONE));
        add("int", object);
        add("str", object);
        add("bool", object);
    }

    ClassInfo add(String name, ClassInfo parent) {
        ClassInfo info = new ClassInfo(name, parent);
        classes.put(name, info);
        return info;
    }

    /** The class of that name, or null. */
    public ClassInfo find(String name) {
        return classes.get(name);
    }

    /** Whether a value of type {@code from} may be stored where {@code to} is expected. */
    public boolean isAssignable(ValueType from, ValueType to) {
        if (from.equals(to) || to.equals(ValueType.OBJECT)) {
            return true;
        }
        if (from.equals(ValueType.NONE)) {
            return !to.isPrimitive();
        }
        if (to instanceof ListValueType target) {
            // [] fits every list; [None] fits lists whose elements may be None.
            return from.equals(ValueType.EMPTY)
                    || from instanceof ListValueType source
                    && source.elementType().equals(ValueType.NONE)
                    && isAssignable(ValueType.NONE, target.elementType());
        }
        return from instanceof ClassValueType source
                && to instanceof ClassValueType target
                && ancestors(source.className()).contains(target.className());
    }

    /** The most specific type that both types can be assigned to. */
    public ValueType join(ValueType first, ValueType second) {
        if (isAssignable(first, second)) {
            return second;
        }
        if (isAssignable(second, first)) {
            return first;
        }
        if (first instanceof ClassValueType a && second instanceof ClassValueType b) {
            Set<String> shared = ancestors(a.className());
            for (ClassInfo c = find(b.className()); c != null; c = c.parent()) {
                if (shared.contains(c.name())) {
                    return new ClassValueType(c.name());
                }
            }
        }
        return ValueType.OBJECT;
    }

    /** The class itself and all its superclasses. */
    private Set<String> ancestors(String name) {
        Set<String> names = new HashSet<>();
        for (ClassInfo c = find(name); c != null; c = c.parent()) {
            names.add(c.name());
        }
        return names;
    }
}
