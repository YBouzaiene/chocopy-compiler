package chocopy.ast;

import chocopy.ast.Expr.Identifier;
import chocopy.ast.Expr.Literal;

import java.util.List;

/** Anything that introduces a name into a scope. */
public sealed interface Declaration extends Node {

    record ClassDef(
            Location location,
            Identifier name,
            Identifier superClass,
            List<Declaration> declarations) implements Declaration {
    }

    record FuncDef(
            Location location,
            Identifier name,
            List<Node.TypedVar> params,
            TypeAnnotation returnType,
            List<Declaration> declarations,
            List<Stmt> statements) implements Declaration {
    }

    record VarDef(Location location, Node.TypedVar var, Literal value) implements Declaration {
    }

    record GlobalDecl(Location location, Identifier variable) implements Declaration {
    }

    record NonLocalDecl(Location location, Identifier variable) implements Declaration {
    }
}
