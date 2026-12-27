package chocopy.ast;

/**
 * A node of the abstract syntax tree.
 *
 * <p>Every node is a record. Its simple class name is the "kind" written to
 * JSON and its components are the JSON properties.
 */
public sealed interface Node
        permits Program, Declaration, Stmt, Expr, TypeAnnotation,
                Node.TypedVar, Node.Errors, Node.CompilerError {

    Location location();

    /** A name with its declared type, as in {@code x: int}. */
    record TypedVar(Location location, Expr.Identifier identifier, TypeAnnotation type)
            implements Node {
    }

    /** All errors found in a program. */
    record Errors(Location location, java.util.List<CompilerError> errors) implements Node {
    }

    /** One error message attached to a place in the source. */
    record CompilerError(Location location, String message, boolean syntax) implements Node {
    }
}
