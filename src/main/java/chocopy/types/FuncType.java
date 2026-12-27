package chocopy.types;

import java.util.List;

/** The signature of a function or method. Functions are not values. */
public record FuncType(List<ValueType> parameters, ValueType returnType) implements Type {
}
