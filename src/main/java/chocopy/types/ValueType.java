package chocopy.types;

/** The type of a value: a class or a list. */
public sealed interface ValueType extends Type {

    ValueType OBJECT = new ClassValueType("object");
    ValueType INT = new ClassValueType("int");
    ValueType STR = new ClassValueType("str");
    ValueType BOOL = new ClassValueType("bool");
    /** The type of {@code None}; it cannot be written in a program. */
    ValueType NONE = new ClassValueType("<None>");
    /** The type of {@code []}; it cannot be written in a program. */
    ValueType EMPTY = new ClassValueType("<Empty>");

    /** True for the types whose values can never be {@code None}. */
    default boolean isPrimitive() {
        return equals(INT) || equals(STR) || equals(BOOL);
    }

    record ClassValueType(String className) implements ValueType {
        @Override
        public String toString() {
            return className;
        }
    }

    record ListValueType(ValueType elementType) implements ValueType {
        @Override
        public String toString() {
            return "[" + elementType + "]";
        }
    }
}
