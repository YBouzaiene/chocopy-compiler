package chocopy.codegen;

import chocopy.ast.TypeAnnotation;
import chocopy.ast.TypeAnnotation.ClassType;
import chocopy.ast.TypeAnnotation.ListType;
import chocopy.types.ValueType;

/** Converts types written in declarations. */
final class Types {
    private Types() {
    }

    static ValueType of(TypeAnnotation annotation) {
        return switch (annotation) {
            case ClassType type -> new ValueType.ClassValueType(type.className());
            case ListType list -> new ValueType.ListValueType(of(list.elementType()));
        };
    }
}
