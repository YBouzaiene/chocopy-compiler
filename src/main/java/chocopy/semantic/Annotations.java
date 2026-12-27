package chocopy.semantic;

import chocopy.ast.Expr;
import chocopy.ast.Node;
import chocopy.ast.Node.CompilerError;
import chocopy.types.Type;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * What analysis adds to a syntax tree: inferred types and error messages.
 *
 * <p>The tree itself stays unchanged. Entries are keyed by node identity,
 * because two equal records may sit in different places.
 */
public final class Annotations {
    private final Map<Expr, Type> types = new IdentityHashMap<>();
    private final Map<Node, String> messages = new IdentityHashMap<>();
    private final List<CompilerError> errors = new ArrayList<>();

    /** Reports an error on a node. Only the first error of a node is kept. */
    void report(Node node, String message) {
        if (messages.putIfAbsent(node, message) == null) {
            errors.add(new CompilerError(node.location(), message, false));
        }
    }

    void setType(Expr expression, Type type) {
        types.put(expression, type);
    }

    /** The inferred type of a node, or null if it has none. */
    public Type typeOf(Node node) {
        return types.get(node);
    }

    /** The error message of a node, or null if it has none. */
    public String errorOf(Node node) {
        return messages.get(node);
    }

    /** All errors, in the order they were found. */
    public List<CompilerError> errors() {
        return errors;
    }
}
