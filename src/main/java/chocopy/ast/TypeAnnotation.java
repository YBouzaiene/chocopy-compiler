package chocopy.ast;

/** A type as written in the source. */
public sealed interface TypeAnnotation extends Node {

    record ClassType(Location location, String className) implements TypeAnnotation {
    }

    record ListType(Location location, TypeAnnotation elementType) implements TypeAnnotation {
    }
}
