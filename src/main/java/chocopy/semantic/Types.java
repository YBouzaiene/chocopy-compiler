package chocopy.semantic;

import chocopy.ast.TypeAnnotation;
import chocopy.ast.TypeAnnotation.ClassType;
import chocopy.ast.TypeAnnotation.ListType;
import chocopy.types.ValueType;
import chocopy.types.ValueType.ClassValueType;
import chocopy.types.ValueType.ListValueType;

/** Converts types written in the source into the types used by analysis. */
final class Types {
    private Types() {
    }

    static ValueType of(TypeAnnotation annotation) {
        return switch (annotation) {
            case ClassType type -> new ClassValueType(type.className());
            case ListType list -> new ListValueType(of(list.elementType()));
        };
    }
}
