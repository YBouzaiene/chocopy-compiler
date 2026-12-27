package chocopy.semantic;

import chocopy.types.FuncType;
import chocopy.types.ValueType;

import java.util.LinkedHashMap;
import java.util.Map;

/** A class with the attributes and methods it declares itself. */
public final class ClassInfo {
    private final String name;
    private final ClassInfo parent;
    private final Map<String, ValueType> attributes = new LinkedHashMap<>();
    private final Map<String, FuncType> methods = new LinkedHashMap<>();

    ClassInfo(String name, ClassInfo parent) {
        this.name = name;
        this.parent = parent;
    }

    public String name() {
        return name;
    }

    /** The superclass, or null for {@code object}. */
    public ClassInfo parent() {
        return parent;
    }

    void addAttribute(String attribute, ValueType type) {
        attributes.put(attribute, type);
    }

    void addMethod(String method, FuncType type) {
        methods.put(method, type);
    }

    /** True if this class itself, not a superclass, declares the member. */
    boolean declares(String member) {
        return attributes.containsKey(member) || methods.containsKey(member);
    }

    /** The type of an own or inherited attribute, or null. */
    public ValueType attribute(String attribute) {
        ValueType type = attributes.get(attribute);
        return type != null || parent == null ? type : parent.attribute(attribute);
    }

    /** The signature of an own or inherited method, or null. */
    public FuncType method(String method) {
        FuncType type = methods.get(method);
        return type != null || parent == null ? type : parent.method(method);
    }
}
