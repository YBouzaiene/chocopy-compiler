package chocopy.ast;

import java.util.List;

/** The root of the tree: top-level declarations followed by statements. */
public record Program(
        Location location,
        List<Declaration> declarations,
        List<Stmt> statements,
        Node.Errors errors) implements Node {
}
