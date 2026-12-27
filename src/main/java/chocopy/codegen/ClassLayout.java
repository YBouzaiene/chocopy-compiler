package chocopy.codegen;

import chocopy.types.ValueType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where the members of a class are inside its objects and its dispatch table.
 *
 * <p>A subclass starts with a copy of its superclass's members and only appends
 * to them, so code compiled for the superclass works on both.
 */
final class ClassLayout {
    /** Words before the first attribute: type tag, size and dispatch table. */
    private static final int HEADER = 3;

    /** An attribute with its type and the word a new object starts with. */
    record Attribute(ValueType type, String initialWord) {
    }

    private final String name;
    private final int tag;
    private final Map<String, Attribute> attributes;
    private final Map<String, Binding.Function> methods;

    private ClassLayout(String name, int tag, Map<String, Attribute> attributes,
            Map<String, Binding.Function> methods) {
        this.name = name;
        this.tag = tag;
        this.attributes = attributes;
        this.methods = methods;
    }

    static ClassLayout root(String name, int tag) {
        return new ClassLayout(name, tag, new LinkedHashMap<>(), new LinkedHashMap<>());
    }

    ClassLayout subclass(String subclassName, int subclassTag) {
        return new ClassLayout(subclassName, subclassTag,
                new LinkedHashMap<>(attributes), new LinkedHashMap<>(methods));
    }

    void addAttribute(String attribute, ValueType type, String initialWord) {
        attributes.put(attribute, new Attribute(type, initialWord));
    }

    /** Adds a method, or replaces the inherited one in the same slot. */
    void addMethod(String method, Binding.Function function) {
        methods.put(method, function);
    }

    int attributeOffset(String attribute) {
        return 4 * (HEADER + position(attributes, attribute));
    }

    int methodOffset(String method) {
        return 4 * position(methods, method);
    }

    Binding.Function method(String method) {
        return methods.get(method);
    }

    private static int position(Map<String, ?> members, String member) {
        return new ArrayList<>(members.keySet()).indexOf(member);
    }

    String dispatchTable() {
        return "$" + name + "$dispatchTable";
    }

    String prototype() {
        return "$" + name + "$prototype";
    }

    /** Writes the dispatch table and the object that new instances are copied from. */
    void emit(DataSection data) {
        data.words(dispatchTable(),
                methods.values().stream().map(Binding.Function::label).toList());
        List<String> words = new ArrayList<>(
                List.of("" + tag, "" + (HEADER + attributes.size()), dispatchTable()));
        attributes.values().forEach(attribute -> words.add(attribute.initialWord()));
        data.words(prototype(), words);
    }
}
